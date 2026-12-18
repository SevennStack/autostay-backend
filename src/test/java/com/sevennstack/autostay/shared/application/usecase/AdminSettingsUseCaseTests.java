package com.sevennstack.autostay.shared.application.usecase;

import com.sevennstack.autostay.shared.application.model.AdminSetting;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.SystemConfigurationEntry;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.BusinessException;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.repository.SystemConfigurationRepository;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies listing, saving values and managing (create, edit, deactivate) the global rules. */
class AdminSettingsUseCaseTests {
    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1, "admin", Role.ADMINISTRATOR, 1);

    /** The seven rules the system reads, in screen order. */
    private static final List<String> SYSTEM_KEYS = List.of(
            "pricing_grace_period_minutes",
            "pricing_overtime_interval_minutes",
            "reservation_deposit_percentage",
            "reservation_no_show_grace_period_minutes",
            "monthly_visit_discount_min_visits",
            "monthly_visit_discount_percentage",
            "shift_alert_minutes");

    /** Ranges the system rules have in the database, written out so a change to the migration is noticed. */
    private static final Map<String, int[]> RANGES = Map.of(
            "monthly_visit_discount_min_visits", new int[] {1, 100},
            "monthly_visit_discount_percentage", new int[] {0, 100},
            "pricing_grace_period_minutes", new int[] {1, 60},
            "pricing_overtime_interval_minutes", new int[] {1, 60},
            "reservation_deposit_percentage", new int[] {0, 100},
            "reservation_no_show_grace_period_minutes", new int[] {1, 240},
            "shift_alert_minutes", new int[] {1, 120});

    private static SystemConfigurationEntry rule(String key, String value, String description, String group,
            int min, int max, boolean active) {
        return new SystemConfigurationEntry(key, value, description, "Name of " + key, group, "min", min, max, null,
                active);
    }

    /** The seven system rules with in-range values; percentages hold 10 and the others 5. */
    private static List<SystemConfigurationEntry> systemRules() {
        List<SystemConfigurationEntry> entries = new ArrayList<>();
        for (String key : SYSTEM_KEYS) {
            int[] range = RANGES.get(key);
            entries.add(rule(key, key.endsWith("percentage") ? "10" : "5", "Description of " + key, "Group",
                    range[0], range[1], true));
        }
        return entries;
    }

    /** Repository double that behaves like the real one: ordered rules, unique keys, writes only to existing rows. */
    private static final class FakeRepository implements SystemConfigurationRepository {
        private final List<SystemConfigurationEntry> entries;
        private final List<String> events;
        boolean rejectValueWrites;

        FakeRepository(List<SystemConfigurationEntry> entries, List<String> events) {
            this.entries = new ArrayList<>(entries);
            this.events = events;
        }

        @Override
        public Optional<String> findValue(String key) {
            return entries.stream().filter(entry -> entry.key().equals(key))
                    .map(SystemConfigurationEntry::value).findFirst();
        }

        @Override
        public List<SystemConfigurationEntry> findAll() {
            return List.copyOf(entries);
        }

        @Override
        public Optional<SystemConfigurationEntry> findByKey(String key) {
            return entries.stream().filter(entry -> entry.key().equals(key)).findFirst();
        }

        @Override
        public void insert(SystemConfigurationEntry rule) {
            if (findByKey(rule.key()).isPresent()) {
                throw new DuplicateKeyException("duplicate key " + rule.key());
            }
            events.add("insert:" + rule.key());
            entries.add(new SystemConfigurationEntry(rule.key(), rule.value(), rule.description(), rule.name(),
                    rule.group(), rule.unit(), rule.min(), rule.max(), rule.reference(), true));
        }

        @Override
        public boolean updateValue(String key, String value) {
            if (rejectValueWrites) {
                return false;
            }
            return replace(key, "write:" + key + "=" + value, e -> new SystemConfigurationEntry(e.key(), value,
                    e.description(), e.name(), e.group(), e.unit(), e.min(), e.max(), e.reference(), e.active()));
        }

        @Override
        public boolean updateDetails(String key, String name, String description, String group, String unit,
                int min, int max) {
            return replace(key, "details:" + key, e -> new SystemConfigurationEntry(e.key(), e.value(), description,
                    name, group, unit, min, max, e.reference(), e.active()));
        }

        @Override
        public boolean setActive(String key, boolean active) {
            return replace(key, "active:" + key + "=" + active, e -> new SystemConfigurationEntry(e.key(), e.value(),
                    e.description(), e.name(), e.group(), e.unit(), e.min(), e.max(), e.reference(), active));
        }

        private boolean replace(String key, String event, java.util.function.UnaryOperator<SystemConfigurationEntry> change) {
            for (int index = 0; index < entries.size(); index++) {
                if (entries.get(index).key().equals(key)) {
                    events.add(event);
                    entries.set(index, change.apply(entries.get(index)));
                    return true;
                }
            }
            return false;
        }
    }

    /** Audit double that records the order of calls relative to the writes. */
    private static final class FakeAudit implements AuditUserContext {
        private final List<String> events;

        FakeAudit(List<String> events) {
            this.events = events;
        }

        @Override
        public void setCurrentUser(int userId) {
            events.add("audit:" + userId);
        }

        @Override
        public void clearCurrentUser() {
            events.add("audit:cleared");
        }
    }

    /** A use case wired to the fakes, with the ordered log of audit calls and writes. */
    private record Harness(AdminSettingsUseCase useCase, FakeRepository repository, List<String> events) {
        static Harness with(List<SystemConfigurationEntry> entries) {
            List<String> events = new ArrayList<>();
            FakeRepository repository = new FakeRepository(entries, events);
            return new Harness(new AdminSettingsUseCase(repository, new FakeAudit(events)), repository, events);
        }

        static Harness seeded() {
            return with(systemRules());
        }

        /** The seven system rules plus one rule an administrator created (value 20, range 0 to 100). */
        static Harness withCustomRule() {
            List<SystemConfigurationEntry> entries = new ArrayList<>(systemRules());
            entries.add(rule("late_checkout_minutes", "20", "Custom", "Extras", 0, 100, true));
            return with(entries);
        }

        List<String> writes() {
            return events.stream().filter(event -> !event.startsWith("audit:")).toList();
        }

        AdminSetting setting(String key) {
            return useCase.list(ADMIN).stream().filter(setting -> setting.key().equals(key))
                    .findFirst().orElseThrow();
        }
    }

    private static BigDecimal n(int value) {
        return BigDecimal.valueOf(value);
    }

    private static Map<String, BigDecimal> change(String key, String value) {
        Map<String, BigDecimal> changes = new LinkedHashMap<>();
        changes.put(key, value == null ? null : new BigDecimal(value));
        return changes;
    }

    private static <T extends BusinessException> void assertRejectedWith(Class<T> type, String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(type,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }

    private static void assertNothingHappened(Harness harness) {
        assertThat(harness.events()).as("no write and no audit actor").isEmpty();
    }

    // ---- list --------------------------------------------------------------------------------

    @Test
    void listsEveryRuleInScreenOrderWithItsMetadata() {
        List<AdminSetting> settings = Harness.seeded().useCase().list(ADMIN);

        assertThat(settings).extracting(AdminSetting::key).containsExactlyElementsOf(SYSTEM_KEYS);
        assertThat(settings).allSatisfy(setting -> {
            assertThat(setting.description()).isEqualTo("Description of " + setting.key());
            assertThat(setting.name()).isEqualTo("Name of " + setting.key());
            assertThat(setting.group()).isEqualTo("Group");
            assertThat(setting.unit()).isEqualTo("min");
            assertThat(setting.min()).isEqualTo(RANGES.get(setting.key())[0]);
            assertThat(setting.max()).isEqualTo(RANGES.get(setting.key())[1]);
            assertThat(setting.active()).isTrue();
            assertThat(setting.system()).as("%s is a system rule", setting.key()).isTrue();
        });
        assertThat(settings.getFirst().value()).isEqualByComparingTo(n(5));
    }

    @Test
    void customRulesAreListedAfterTheSystemOnesActiveOrNot() {
        List<SystemConfigurationEntry> entries = new ArrayList<>(systemRules());
        entries.add(rule("late_checkout_minutes", "20", null, "Extras", 0, 100, true));
        entries.add(rule("old_rule", "7", null, "Extras", 0, 10, false));

        List<AdminSetting> settings = Harness.with(entries).useCase().list(ADMIN);

        assertThat(settings).extracting(AdminSetting::key).containsExactlyElementsOf(
                java.util.stream.Stream.concat(SYSTEM_KEYS.stream(), java.util.stream.Stream.of(
                        "late_checkout_minutes", "old_rule")).toList());
        assertThat(settings.get(7).system()).isFalse();
        assertThat(settings.get(7).active()).isTrue();
        assertThat(settings.get(8).active()).isFalse();
        assertThat(settings.get(8).value()).isEqualByComparingTo(n(7));
    }

    @Test
    void aMissingOrBlankDescriptionIsNullAndAnEdgeSpaceIsTrimmed() {
        List<SystemConfigurationEntry> entries = new ArrayList<>(systemRules());
        entries.replaceAll(e -> switch (e.key()) {
            case "shift_alert_minutes" -> rule(e.key(), "5", null, "Group", 1, 120, true);
            case "pricing_grace_period_minutes" -> rule(e.key(), "5", "   ", "Group", 1, 60, true);
            case "reservation_deposit_percentage" -> rule(e.key(), "10", "  Anticipo: ñandú, 100 %.  ", "Group", 0, 100, true);
            default -> e;
        });

        Harness harness = Harness.with(entries);

        assertThat(harness.setting("shift_alert_minutes").description()).isNull();
        assertThat(harness.setting("pricing_grace_period_minutes").description()).isNull();
        assertThat(harness.setting("reservation_deposit_percentage").description())
                .isEqualTo("Anticipo: ñandú, 100 %.");
    }

    @Test
    void onlyAdministratorsCanListRules() {
        AdminSettingsUseCase useCase = Harness.seeded().useCase();

        for (Role role : Role.values()) {
            if (role == Role.ADMINISTRATOR) {
                continue;
            }
            assertThatThrownBy(() -> useCase.list(new AuthenticatedUser(2, "someone", role, 1)))
                    .as("role %s", role).isInstanceOf(ForbiddenException.class);
        }
        assertThatThrownBy(() -> useCase.list(null)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void aMissingSystemRuleStillFailsTheList() {
        List<SystemConfigurationEntry> entries = new ArrayList<>(systemRules());
        entries.removeIf(entry -> entry.key().equals("pricing_grace_period_minutes"));

        assertThatThrownBy(() -> Harness.with(entries).useCase().list(ADMIN))
                .isInstanceOf(InvalidSystemConfigurationException.class)
                .hasMessageContaining("pricing_grace_period_minutes");
    }

    @Test
    void aBlankOrInvalidStoredValueStillFailsTheList() {
        for (String[] bad : new String[][] {{"shift_alert_minutes", " "}, {"shift_alert_minutes", "abc"},
                {"shift_alert_minutes", "0"}, {"reservation_deposit_percentage", "101"},
                {"shift_alert_minutes", "5.5"}}) {
            List<SystemConfigurationEntry> entries = new ArrayList<>(systemRules());
            entries.replaceAll(e -> e.key().equals(bad[0])
                    ? rule(e.key(), bad[1], "Has a description", "Group", RANGES.get(bad[0])[0], RANGES.get(bad[0])[1], true)
                    : e);
            assertThatThrownBy(() -> Harness.with(entries).useCase().list(ADMIN))
                    .as("%s = '%s'", bad[0], bad[1]).isInstanceOf(InvalidSystemConfigurationException.class);
        }
    }

    @Test
    void aCustomRuleWithANonIntegerStoredValueFailsTheList() {
        List<SystemConfigurationEntry> entries = new ArrayList<>(systemRules());
        entries.add(rule("late_checkout_minutes", "abc", null, "Extras", 0, 100, true));

        assertThatThrownBy(() -> Harness.with(entries).useCase().list(ADMIN))
                .isInstanceOf(InvalidSystemConfigurationException.class);
    }

    // ---- save values -------------------------------------------------------------------------

    @Test
    void updateChangesOnlyTheSentKeysAndReturnsTheCompleteListWithMetadata() {
        Harness harness = Harness.seeded();

        List<AdminSetting> result = harness.useCase().update(ADMIN, change("shift_alert_minutes", "20"));

        assertThat(result).extracting(AdminSetting::key).containsExactlyElementsOf(SYSTEM_KEYS);
        assertThat(harness.writes()).containsExactly("write:shift_alert_minutes=20");
        assertThat(result).filteredOn(s -> s.key().equals("shift_alert_minutes"))
                .singleElement().satisfies(s -> {
                    assertThat(s.value()).isEqualByComparingTo(n(20));
                    assertThat(s.description()).isEqualTo("Description of shift_alert_minutes");
                    assertThat(s.name()).isEqualTo("Name of shift_alert_minutes");
                });
        assertThat(result).filteredOn(s -> !s.key().equals("shift_alert_minutes"))
                .allSatisfy(s -> assertThat(s.value()).isEqualByComparingTo(
                        s.key().endsWith("percentage") ? BigDecimal.TEN : n(5)));
    }

    @Test
    void updateAcceptsTheLowestAndHighestValueOfEverySystemRule() {
        for (Map.Entry<String, int[]> range : RANGES.entrySet()) {
            for (int accepted : range.getValue()) {
                Harness harness = Harness.seeded();
                harness.useCase().update(ADMIN, change(range.getKey(), Integer.toString(accepted)));
                assertThat(harness.setting(range.getKey()).value()).as("%s = %d", range.getKey(), accepted)
                        .isEqualByComparingTo(n(accepted));
            }
        }
    }

    @Test
    void updateRejectsOneBelowTheLowestAndOneAboveTheHighestValueOfEverySystemRule() {
        for (Map.Entry<String, int[]> range : RANGES.entrySet()) {
            for (int rejected : new int[] {range.getValue()[0] - 1, range.getValue()[1] + 1}) {
                Harness harness = Harness.seeded();
                assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                        () -> harness.useCase().update(ADMIN, change(range.getKey(), Integer.toString(rejected))));
                assertNothingHappened(harness);
            }
        }
    }

    @Test
    void theGracePeriodCannotBeZeroBecausePricingAndBillingNeedAPositiveValue() {
        Harness harness = Harness.seeded();

        assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                () -> harness.useCase().update(ADMIN, change("pricing_grace_period_minutes", "0")));
    }

    @Test
    void updateRejectsNullDecimalNegativeAndHugeValues() {
        for (String value : new String[] {null, "10.5", "-5", "1e999999999", "99999999999999999999"}) {
            Harness harness = Harness.seeded();
            assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                    () -> harness.useCase().update(ADMIN, change("shift_alert_minutes", value)));
            assertNothingHappened(harness);
        }
    }

    @Test
    void aValueWrittenWithATrailingZeroDecimalIsStoredAsAnInteger() {
        Harness harness = Harness.seeded();

        harness.useCase().update(ADMIN, change("shift_alert_minutes", "10.0"));
        harness.useCase().update(ADMIN, change("pricing_grace_period_minutes", "2E+1"));

        assertThat(harness.writes()).containsExactly("write:shift_alert_minutes=10", "write:pricing_grace_period_minutes=20");
    }

    @Test
    void updateRejectsAnUnknownKeyEvenWhenOtherKeysAreValid() {
        Harness harness = Harness.seeded();
        Map<String, BigDecimal> changes = change("shift_alert_minutes", "20");
        changes.put("some_other_key", BigDecimal.ONE);

        assertRejectedWith(InvalidRequestException.class, "unknown_setting",
                () -> harness.useCase().update(ADMIN, changes));
        assertNothingHappened(harness);
    }

    @Test
    void updateRejectsNoChanges() {
        Harness harness = Harness.seeded();

        assertRejectedWith(InvalidRequestException.class, "invalid_request", () -> harness.useCase().update(ADMIN, Map.of()));
        assertRejectedWith(InvalidRequestException.class, "invalid_request", () -> harness.useCase().update(ADMIN, null));
        assertNothingHappened(harness);
    }

    @Test
    void updateIsAllOrNothingWhenOneValueIsInvalid() {
        Harness harness = Harness.seeded();
        Map<String, BigDecimal> changes = new LinkedHashMap<>();
        changes.put("shift_alert_minutes", n(20));
        changes.put("reservation_deposit_percentage", n(101));

        assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                () -> harness.useCase().update(ADMIN, changes));
        assertNothingHappened(harness);
        assertThat(harness.setting("shift_alert_minutes").value()).isEqualByComparingTo(n(5));
    }

    @Test
    void updateByAnyRoleOtherThanAdministratorIsForbiddenAndWritesNothing() {
        for (Role role : Role.values()) {
            if (role == Role.ADMINISTRATOR) {
                continue;
            }
            Harness harness = Harness.seeded();
            assertThatThrownBy(() -> harness.useCase().update(
                    new AuthenticatedUser(2, "someone", role, 1), change("shift_alert_minutes", "20")))
                    .as("role %s", role).isInstanceOf(ForbiddenException.class);
            assertNothingHappened(harness);
        }
        Harness harness = Harness.seeded();
        assertThatThrownBy(() -> harness.useCase().update(null, change("shift_alert_minutes", "20")))
                .isInstanceOf(ForbiddenException.class);
        assertNothingHappened(harness);
    }

    @Test
    void updateSetsTheAuditActorBeforeAnyWrite() {
        Harness harness = Harness.seeded();
        Map<String, BigDecimal> changes = new LinkedHashMap<>();
        changes.put("shift_alert_minutes", n(20));
        changes.put("pricing_grace_period_minutes", n(12));

        harness.useCase().update(ADMIN, changes);

        assertThat(harness.events()).containsExactly(
                "audit:1", "write:shift_alert_minutes=20", "write:pricing_grace_period_minutes=12");
    }

    @Test
    void updateFailsAsAServerConfigurationErrorWhenAKnownRowCannotBeWritten() {
        Harness harness = Harness.seeded();
        harness.repository().rejectValueWrites = true;

        assertThatThrownBy(() -> harness.useCase().update(ADMIN, change("shift_alert_minutes", "20")))
                .isInstanceOf(InvalidSystemConfigurationException.class)
                .hasMessageContaining("shift_alert_minutes");
    }

    @Test
    void updateUsesTheRangeOfTheRuleItselfSoCustomRulesAreValidatedToo() {
        Harness harness = Harness.withCustomRule();

        harness.useCase().update(ADMIN, change("late_checkout_minutes", "100"));
        assertThat(harness.setting("late_checkout_minutes").value()).isEqualByComparingTo(n(100));

        assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                () -> harness.useCase().update(ADMIN, change("late_checkout_minutes", "101")));
    }

    @Test
    void updateDoesNotAcceptADeactivatedRule() {
        Harness harness = Harness.withCustomRule();
        harness.useCase().setActive(ADMIN, "late_checkout_minutes", false);
        harness.events().clear();

        assertRejectedWith(InvalidRequestException.class, "unknown_setting",
                () -> harness.useCase().update(ADMIN, change("late_checkout_minutes", "30")));
        assertNothingHappened(harness);
    }

    // ---- create ------------------------------------------------------------------------------

    private static AdminSetting create(Harness harness, String key, String name, String description, String group,
            String unit, BigDecimal min, BigDecimal max, BigDecimal value) {
        return harness.useCase().create(ADMIN, key, name, description, group, unit, min, max, value);
    }

    private static AdminSetting createValid(Harness harness) {
        return create(harness, "late_checkout_minutes", "Salida tardía", "Minutos sin cobro.", "Extras", "min",
                n(0), n(60), n(15));
    }

    @Test
    void createStoresTheRuleAndReturnsItActiveAndNotSystemAfterAuditingTheActor() {
        Harness harness = Harness.seeded();

        AdminSetting created = createValid(harness);

        assertThat(created).satisfies(rule -> {
            assertThat(rule.key()).isEqualTo("late_checkout_minutes");
            assertThat(rule.name()).isEqualTo("Salida tardía");
            assertThat(rule.description()).isEqualTo("Minutos sin cobro.");
            assertThat(rule.group()).isEqualTo("Extras");
            assertThat(rule.unit()).isEqualTo("min");
            assertThat(rule.min()).isZero();
            assertThat(rule.max()).isEqualTo(60);
            assertThat(rule.value()).isEqualByComparingTo(n(15));
            assertThat(rule.active()).isTrue();
            assertThat(rule.system()).isFalse();
        });
        assertThat(harness.events()).containsExactly("audit:1", "insert:late_checkout_minutes");
        assertThat(harness.useCase().list(ADMIN)).extracting(AdminSetting::key).last().isEqualTo("late_checkout_minutes");
    }

    @Test
    void createTrimsTextAndTurnsABlankDescriptionIntoNull() {
        Harness harness = Harness.seeded();

        AdminSetting created = create(harness, "late_checkout_minutes", "  Salida tardía  ", "   ", " Extras ", " min ",
                n(0), n(60), n(15));

        assertThat(created.name()).isEqualTo("Salida tardía");
        assertThat(created.description()).isNull();
        assertThat(created.group()).isEqualTo("Extras");
        assertThat(created.unit()).isEqualTo("min");
    }

    @Test
    void createAcceptsTheEdgesOfEveryField() {
        String key100 = "a" + "b".repeat(99);
        AdminSetting created = create(Harness.seeded(), key100, "n".repeat(100), "d".repeat(255), "g".repeat(60),
                "u".repeat(20), n(1_000_000), n(1_000_000), n(1_000_000));
        assertThat(created.key()).hasSize(100);
        assertThat(created.max()).isEqualTo(1_000_000);

        assertThat(create(Harness.seeded(), "abc", "N", null, "G", "u", n(0), n(0), n(0)).key()).isEqualTo("abc");
        assertThat(create(Harness.seeded(), "a_1", "N", null, "G", "u", n(5), n(5), n(5)).value()).isEqualByComparingTo(n(5));
    }

    @Test
    void createRejectsAMalformedKeyOrText() {
        String[] badKeys = {null, "", "ab", "Abc", "1abc", "has space", "with-dash", "ñandú", "a" + "b".repeat(100)};
        for (String key : badKeys) {
            Harness harness = Harness.seeded();
            assertRejectedWith(InvalidRequestException.class, "invalid_request",
                    () -> create(harness, key, "Name", null, "Group", "min", n(0), n(10), n(5)));
            assertNothingHappened(harness);
        }
        String[][] badTexts = {{null, "Group", "min", null}, {" ", "Group", "min", null}, {"n".repeat(101), "Group", "min", null},
                {"Name", null, "min", null}, {"Name", "", "min", null}, {"Name", "g".repeat(61), "min", null},
                {"Name", "Group", null, null}, {"Name", "Group", " ", null}, {"Name", "Group", "u".repeat(21), null},
                {"Name", "Group", "min", "d".repeat(256)}};
        for (String[] text : badTexts) {
            Harness harness = Harness.seeded();
            assertRejectedWith(InvalidRequestException.class, "invalid_request",
                    () -> create(harness, "late_checkout_minutes", text[0], text[3], text[1], text[2], n(0), n(10), n(5)));
            assertNothingHappened(harness);
        }
    }

    @Test
    void createRejectsABadRange() {
        BigDecimal[][] badRanges = {{null, n(10)}, {n(0), null}, {new BigDecimal("1.5"), n(10)}, {n(0), new BigDecimal("9.5")},
                {n(-1), n(10)}, {n(0), n(1_000_001)}, {n(11), n(10)}, {new BigDecimal("1e999999999"), n(10)}};
        for (BigDecimal[] range : badRanges) {
            Harness harness = Harness.seeded();
            assertRejectedWith(InvalidRequestException.class, "invalid_setting_range",
                    () -> create(harness, "late_checkout_minutes", "Name", null, "Group", "min", range[0], range[1], n(5)));
            assertNothingHappened(harness);
        }
    }

    @Test
    void createRejectsAValueOutsideItsRangeOrNotAnInteger() {
        for (BigDecimal value : new BigDecimal[] {null, n(-1), n(11), new BigDecimal("5.5"), new BigDecimal("1e999999999")}) {
            Harness harness = Harness.seeded();
            assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                    () -> create(harness, "late_checkout_minutes", "Name", null, "Group", "min", n(0), n(10), value));
            assertNothingHappened(harness);
        }
    }

    @Test
    void createRejectsATakenKeyIncludingTheSystemOnes() {
        Harness harness = Harness.seeded();
        createValid(harness);

        assertRejectedWith(ConflictException.class, "setting_already_exists", () -> createValid(harness));
        assertRejectedWith(ConflictException.class, "setting_already_exists",
                () -> create(harness, "shift_alert_minutes", "Name", null, "Group", "min", n(0), n(10), n(5)));
    }

    @Test
    void createByAnyRoleOtherThanAdministratorIsForbiddenAndWritesNothing() {
        for (Role role : Role.values()) {
            if (role == Role.ADMINISTRATOR) {
                continue;
            }
            Harness harness = Harness.seeded();
            assertThatThrownBy(() -> harness.useCase().create(new AuthenticatedUser(2, "someone", role, 1),
                    "late_checkout_minutes", "Name", null, "Group", "min", n(0), n(10), n(5)))
                    .as("role %s", role).isInstanceOf(ForbiddenException.class);
            assertNothingHappened(harness);
        }
    }

    // ---- edit details ------------------------------------------------------------------------

    private static AdminSetting edit(Harness harness, String key, String name, String description, String group,
            String unit, BigDecimal min, BigDecimal max) {
        return harness.useCase().updateDetails(ADMIN, key, name, description, group, unit, min, max);
    }

    @Test
    void aCustomRuleCanChangeEveryDescriptiveFieldAndItsRangeButKeepsItsValue() {
        Harness harness = Harness.withCustomRule();

        AdminSetting edited = edit(harness, "late_checkout_minutes", "Nuevo nombre", "Nueva descripción", "Otro grupo",
                "horas", n(10), n(50));

        assertThat(edited).satisfies(rule -> {
            assertThat(rule.name()).isEqualTo("Nuevo nombre");
            assertThat(rule.description()).isEqualTo("Nueva descripción");
            assertThat(rule.group()).isEqualTo("Otro grupo");
            assertThat(rule.unit()).isEqualTo("horas");
            assertThat(rule.min()).isEqualTo(10);
            assertThat(rule.max()).isEqualTo(50);
            assertThat(rule.value()).isEqualByComparingTo(n(20));
            assertThat(rule.key()).isEqualTo("late_checkout_minutes");
        });
        assertThat(harness.events()).containsExactly("audit:1", "details:late_checkout_minutes");
    }

    @Test
    void aRangeThatLeavesTheCurrentValueOutsideIsRejected() {
        Harness harness = Harness.withCustomRule();

        assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                () -> edit(harness, "late_checkout_minutes", "Name", null, "Group", "min", n(21), n(50)));
        assertRejectedWith(InvalidRequestException.class, "invalid_setting_value",
                () -> edit(harness, "late_checkout_minutes", "Name", null, "Group", "min", n(0), n(19)));
        assertNothingHappened(harness);
    }

    @Test
    void editRejectsABadRangeOrText() {
        Harness harness = Harness.withCustomRule();

        assertRejectedWith(InvalidRequestException.class, "invalid_setting_range",
                () -> edit(harness, "late_checkout_minutes", "Name", null, "Group", "min", n(30), n(10)));
        assertRejectedWith(InvalidRequestException.class, "invalid_setting_range",
                () -> edit(harness, "late_checkout_minutes", "Name", null, "Group", "min", n(0), new BigDecimal("9.5")));
        assertRejectedWith(InvalidRequestException.class, "invalid_request",
                () -> edit(harness, "late_checkout_minutes", " ", null, "Group", "min", n(0), n(50)));
        assertRejectedWith(InvalidRequestException.class, "invalid_request",
                () -> edit(harness, "late_checkout_minutes", "Name", "d".repeat(256), "Group", "min", n(0), n(50)));
        assertNothingHappened(harness);
    }

    @Test
    void editingAnUnknownRuleIsNotFound() {
        Harness harness = Harness.seeded();

        assertRejectedWith(ResourceNotFoundException.class, "setting_not_found",
                () -> edit(harness, "nope", "Name", null, "Group", "min", n(0), n(10)));
        assertRejectedWith(ResourceNotFoundException.class, "setting_not_found",
                () -> edit(harness, null, "Name", null, "Group", "min", n(0), n(10)));
        assertNothingHappened(harness);
    }

    @Test
    void aSystemRuleCanChangeItsNameAndDescriptionOnly() {
        Harness harness = Harness.seeded();
        int[] range = RANGES.get("shift_alert_minutes");

        AdminSetting edited = edit(harness, "shift_alert_minutes", "Aviso del tablero", "Otro texto", "Group", "min",
                n(range[0]), n(range[1]));

        assertThat(edited.name()).isEqualTo("Aviso del tablero");
        assertThat(edited.description()).isEqualTo("Otro texto");
        assertThat(edited.system()).isTrue();
        assertThat(harness.events()).containsExactly("audit:1", "details:shift_alert_minutes");
    }

    @Test
    void aSystemRuleCannotChangeItsGroupUnitOrRange() {
        int[] range = RANGES.get("pricing_grace_period_minutes");
        Object[][] attempts = {{"Otro grupo", "min", range[0], range[1]}, {"Group", "horas", range[0], range[1]},
                {"Group", "min", 0, range[1]}, {"Group", "min", range[0], range[1] + 1}};
        for (Object[] attempt : attempts) {
            Harness harness = Harness.seeded();
            assertRejectedWith(ConflictException.class, "setting_protected",
                    () -> edit(harness, "pricing_grace_period_minutes", "Name", null, (String) attempt[0],
                            (String) attempt[1], n((Integer) attempt[2]), n((Integer) attempt[3])));
            assertNothingHappened(harness);
        }
    }

    @Test
    void editByAnyRoleOtherThanAdministratorIsForbiddenAndWritesNothing() {
        for (Role role : Role.values()) {
            if (role == Role.ADMINISTRATOR) {
                continue;
            }
            Harness harness = Harness.withCustomRule();
            assertThatThrownBy(() -> harness.useCase().updateDetails(new AuthenticatedUser(2, "someone", role, 1),
                    "late_checkout_minutes", "Name", null, "Group", "min", n(0), n(50)))
                    .as("role %s", role).isInstanceOf(ForbiddenException.class);
            assertNothingHappened(harness);
        }
    }

    // ---- deactivate and reactivate -----------------------------------------------------------

    @Test
    void aCustomRuleCanBeDeactivatedAndReactivated() {
        Harness harness = Harness.withCustomRule();

        AdminSetting off = harness.useCase().setActive(ADMIN, "late_checkout_minutes", false);
        AdminSetting on = harness.useCase().setActive(ADMIN, "late_checkout_minutes", true);

        assertThat(off.active()).isFalse();
        assertThat(on.active()).isTrue();
        assertThat(harness.events()).containsExactly("audit:1", "active:late_checkout_minutes=false",
                "audit:1", "active:late_checkout_minutes=true");
    }

    @Test
    void aSystemRuleCannotBeDeactivated() {
        for (String key : SYSTEM_KEYS) {
            Harness harness = Harness.seeded();
            assertRejectedWith(ConflictException.class, "setting_protected",
                    () -> harness.useCase().setActive(ADMIN, key, false));
            assertNothingHappened(harness);
            assertThat(harness.setting(key).active()).isTrue();
        }
    }

    @Test
    void activatingAnUnknownRuleIsNotFound() {
        Harness harness = Harness.seeded();

        assertRejectedWith(ResourceNotFoundException.class, "setting_not_found",
                () -> harness.useCase().setActive(ADMIN, "nope", false));
        assertRejectedWith(ResourceNotFoundException.class, "setting_not_found",
                () -> harness.useCase().setActive(ADMIN, null, true));
        assertNothingHappened(harness);
    }

    @Test
    void activateByAnyRoleOtherThanAdministratorIsForbiddenAndWritesNothing() {
        for (Role role : Role.values()) {
            if (role == Role.ADMINISTRATOR) {
                continue;
            }
            Harness harness = Harness.withCustomRule();
            assertThatThrownBy(() -> harness.useCase().setActive(new AuthenticatedUser(2, "someone", role, 1),
                    "late_checkout_minutes", false)).as("role %s", role).isInstanceOf(ForbiddenException.class);
            assertNothingHappened(harness);
        }
    }
}
