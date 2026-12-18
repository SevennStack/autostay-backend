[33mcommit 2991f320198c5e3ea82da38d4c69d6636622ad3d[m[33m ([m[1;36mHEAD -> [m[1;32mdevelop[m[33m)[m
Author: JCR2005 <juanrodriguez202231970@cunoc.edu.gt>
Date:   Fri Dec 18 16:39:00 2026 -0600

    Docu final

[33mcommit 9e6d779a10fd57eee1062987bfb1491b36874025[m[33m ([m[1;31morigin/develop[m[33m)[m
Merge: 06a4418 b8c0398
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 16:54:29 2026 -0600

    Merge branch 'develop' of github.com:SevennStack/autostay-backend into develop

[33mcommit b8c039877eef89bf3f8567a57a1c2ea67717db34[m
Merge: 05f42b6 6fc7f95
Author: Vicente Matías <85279683+VicenteM325@users.noreply.github.com>
Date:   Fri Dec 18 16:24:48 2026 -0600

    Merge pull request #62 from SevennStack/feature/configuracion-descripcion-ajustes
    
    Feat: rule management to the configuration screen and api

[33mcommit 06a4418d18b05cff6c1b23a35483019ce1a49679[m
Merge: 6f3ab03 4458755
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 16:17:33 2026 -0600

    merge: integrar bitacora y reportes

[33mcommit 44587555731e98ab3eb45aa1c93dbf42665c6a7b[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 16:15:17 2026 -0600

    feat: agregar bitacora y reportes gerenciales

[33mcommit 6fc7f95c7d9d0691771c309af4f3d3283423c69f[m[33m ([m[1;31morigin/feature/configuracion-descripcion-ajustes[m[33m)[m
Author: VicenteM325 <vicente.matias.161@gmail.com>
Date:   Fri Dec 18 15:55:10 2026 -0600

    Feat: rule management to the configuracion screen and api

[33mcommit 05f42b658aafa78f0d20e55d384a08a9091e68a4[m
Merge: 2552ff4 551e5ac
Author: Vicente Matías <85279683+VicenteM325@users.noreply.github.com>
Date:   Fri Dec 18 14:06:31 2026 -0600

    Merge pull request #45 from SevennStack/qa/ea-05-controles-seguridad
    
    Reviewing - QA/ea 05 controles seguridad

[33mcommit 551e5acc769330c45b549456a8aa3903570343ec[m
Author: VicenteM325 <vicente.matias.161@gmail.com>
Date:   Fri Dec 18 13:55:53 2026 -0600

    Semgrep v2: custom rules, 95-endpoint access matrix and plate/audit flow tests
    
    Runs against develop 2552ff4. Report EA-05 run 3: findings H-16 to H-23, evidence and known-gap tests.

[33mcommit a58d73a8d98766f195a0a3daf7986409304798c1[m
Author: VicenteM325 <vicente.matias.161@gmail.com>
Date:   Wed Dec 16 22:44:39 2026 -0600

    Fix: Semrep workflow upload artifact from a non-hidden

[33mcommit 751605da545ceb8df3b653bae07c747f73b0bd12[m
Author: VicenteM325 <vicente.matias.161@gmail.com>
Date:   Wed Dec 16 22:36:57 2026 -0600

    Add EA-05 security review report, probes and evidence
    
    Runs 1 and 2 (develop 1095643 and 2c88c2c): findings H-01 to H-15, Semgrep and gitleaks output, black-box probe and schema checks.

[33mcommit dd82f8a4bed9c9ac7d691b3006cabd571b4439da[m
Author: VicenteM325 <vicente.matias.161@gmail.com>
Date:   Wed Dec 16 22:36:33 2026 -0600

    Add security tests: role matrix, input validation and audit trail
    
    Role x endpoint matrix with a guard that fails when an /api endpoint has no role decision. SQL injection and invalid-body checks for users, rooms, branches, rates and quotes. Audit trail checks

[33mcommit 94c71784c601a0fb99513e6c867617825b6f4ba4[m
Author: VicenteM325 <vicente.matias.161@gmail.com>
Date:   Wed Dec 16 22:35:31 2026 -0600

    Add Semgrep static analysis script and CI workflow
    
    Dockerised Semgrep CE with pinned image, ignore rules and a report-only GitHub Actions workflow.

[33mcommit 2552ff4311fa0579b87bb729130b1672138a2102[m
Merge: 6f3ab03 626ed5e
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Fri Dec 18 11:17:26 2026 -0600

    Merge pull request #60 from SevennStack/feature/hu-02-02-cerrar-salida
    
    feat(stays): complete checkout and billing APIs

[33mcommit 626ed5e7a133568934bc5ff770193fbba98ff462[m[33m ([m[1;31morigin/feature/hu-02-02-cerrar-salida[m[33m)[m
Merge: 1191c86 6f3ab03
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 11:15:29 2026 -0600

    merge(develop): preserve housekeeping in partial checkout
    
    Merge the latest develop changes into the checkout feature, preserving the read-only preview and installment payments while creating the housekeeping task only after full settlement

[33mcommit 1191c868ae3062e637a1fb342edbb2c849aaf813[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 10:51:15 2026 -0600

    feat(backend): complete pending checkout and billing APIs
    
    Expose cash method breakdowns, cashier and reopening history, and read-only global settings. Add an authoritative checkout preview and support partial payments by reusing issued charges until the balance is settled.

[33mcommit 6f3ab034c7b48b1fc22d9d206b340aef2f0d9ff3[m
Merge: 55e27e3 32b768f
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 10:17:49 2026 -0600

    Merge branch 'feature/housekeeping-maintenance' into develop

[33mcommit 32b768fa7af23695ce7483740561a356786f75f2[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 10:05:11 2026 -0600

    fix(housekeeping): enable branch manager demo supervision

[33mcommit a279e2cad06261b3722f77a29c75e971c726319d[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 10:00:22 2026 -0600

    fix(identity): enable own password changes with session revocation

[33mcommit 55b09ecba17295bddeafa09f115571d173eb2e74[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 09:58:51 2026 -0600

    fix(inventory): complete physical-count adjustments and category labels

[33mcommit 55e27e3ab1a28997ac372985d47720841a1716f3[m
Merge: 3c275ed 84775e0
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Fri Dec 18 03:46:53 2026 -0600

    Merge pull request #59 from SevennStack/feature/hu-04-02-registrar-pago
    
    feat(billing): add charge history and receipt lookup

[33mcommit 84775e0b40d6bc595d061e49ec79a0dbb0df357a[m[33m ([m[1;31morigin/feature/hu-04-02-registrar-pago[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 03:44:39 2026 -0600

    feat(billing): add charge history and receipt lookup
    
    Add paginated branch-scoped charge history and complete receipt lookup with payment details and remaining balances

[33mcommit 3c275ed5de82f260601122c3d68dd0dd14730d9c[m
Merge: 4ecf4d0 d847391
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Fri Dec 18 03:33:13 2026 -0600

    Merge pull request #58 from SevennStack/feature/hu-06-02-gestionar-pedidos
    
    feat(orders): complete branch order responses

[33mcommit d847391af5853445bac644a8d0ef717a7fc9e877[m[33m ([m[1;31morigin/feature/hu-06-02-gestionar-pedidos[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 03:31:00 2026 -0600

    feat(orders): complete branch order responses
    
    Add room numbers, delivery-time low-stock alerts, and an optional branch-scoped order status listing

[33mcommit 4ecf4d0fe66c5e9f616bfc0540abc740f30f0363[m
Merge: fae394e 5829778
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Fri Dec 18 03:21:35 2026 -0600

    Merge pull request #57 from SevennStack/feature/hu-06-01-mantener-catalogo-productos
    
    feat(orders): include branch stock in product catalog

[33mcommit 5829778a00306155e632f55d7abbf35efa4a8ffb[m[33m ([m[1;31morigin/feature/hu-06-01-mantener-catalogo-productos[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 03:19:21 2026 -0600

     feat(orders): include branch stock in product catalog
    
    Expose branch-scoped product availability through a batched InventoryUseCase read while preserving inventory
    ownership

[33mcommit fae394eb2cc6ccb50451d35f37878c65a426c95e[m
Merge: 8e096d0 3caa389
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Fri Dec 18 03:12:31 2026 -0600

    Merge pull request #56 from SevennStack/feature/hu-05-01-gestionar-reservas
    
    feat(reservations): add quote and enrich reservation responses

[33mcommit 3caa389fd1e45bcf8abf35033acb5e8237ab6b58[m[33m ([m[1;31morigin/feature/hu-05-01-gestionar-reservas[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 03:10:04 2026 -0600

    feat(reservations): add quote and enrich reservation responses

[33mcommit 8e096d0fad1bfbc8ed06dd088dd7207cff0c2f80[m
Merge: 5f397c6 2fb3d6c
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Fri Dec 18 02:57:26 2026 -0600

    Merge pull request #55 from SevennStack/feature/hu-04-02-registrar-pago
    
    feat(billing): expose payment method catalog

[33mcommit 5f397c6aaf1ed6635fb454848609b4cc576434f5[m
Merge: cfe5207 ab03a61
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Fri Dec 18 02:56:37 2026 -0600

    Merge pull request #54 from SevennStack/feature/hu-02-01-registrar-entrada
    
    feat(pricing): expose stay-shift catalog

[33mcommit ab03a61bc4ab3dceed4d5a2b7ad48945219ab9b4[m[33m ([m[1;31morigin/feature/hu-02-01-registrar-entrada[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 02:54:15 2026 -0600

    feat(pricing): expose stay-shift catalog
    
    Add an authorized read-only endpoint for configured stay shifts, preserving scheduled shift fields in the API response

[33mcommit 2fb3d6cac17052e8fc439757c6f8e58e6665ffa1[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Fri Dec 18 02:51:10 2026 -0600

    feat(pricing): expose stay-shift catalog
    
    Addan authorized read-only endpoint for configured stay shifts, preserving scheduled shift fields in the API response

[33mcommit 4c5849e3542be7ad82b9e867d5a6cc6eafc901af[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Fri Dec 18 00:23:34 2026 -0600

    feat(housekeeping): implement cleaning and maintenance lifecycle

[33mcommit cfe52071ff3d6892f1c0e7d239de6a41eff4ee1b[m
Merge: 6f8e35b a45e34a
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Thu Dec 17 23:50:36 2026 -0600

    test data

[33mcommit a45e34ae8f1b7db0503c4022697599b9dcbeaa2f[m[33m ([m[1;31morigin/feature/script[m[33m)[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Thu Dec 17 23:49:12 2026 -0600

    test data

[33mcommit 6f8e35b89400ba8349cbb7db96d356dea1fbc18c[m
Merge: 5a5601b c351881
Author: Marco Chiché <80069809+Marco131-xel@users.noreply.github.com>
Date:   Thu Dec 17 23:47:33 2026 -0600

    Merge pull request #53 from SevennStack/feature/script
    
    TT-CORE-02: modelo relacional, diagramas Barker/ER y datos de demostración

[33mcommit c3518819be4358550429883e2c7e4732166109b8[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Thu Dec 17 23:05:19 2026 -0600

    create diagram barker and ER

[33mcommit 5a5601b1143c8e793858b6920a6cadaf57b0058a[m
Merge: c299247 328ee7c
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Thu Dec 17 19:22:03 2026 -0600

    Merge pull request #52 from SevennStack/feature/catalogo-pedidos-checkout
    
    feat(orders): add catalog, order lifecycle, and checkout

[33mcommit 328ee7cb9f938bddaf21f23becf1dbc6729f0fe5[m[33m ([m[1;31morigin/feature/catalogo-pedidos-checkout[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 19:17:57 2026 -0600

    feat(orders): add catalog and order lifecycle
    
    Add server-priced orders, inventory compensation, and transactional checkout settlement

[33mcommit c2992477591073d3d5947a52fa68f633fdd15a45[m
Merge: 5fcc0d2 51d1352
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Thu Dec 17 18:02:11 2026 -0600

    Merge pull request #51 from SevennStack/feature/hu-05-01-gestionar-reservas
    
    feat(reservations): implement reservation lifecycle

[33mcommit 51d13525d750a883880c820875e6b526d4fb73e9[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 17:59:46 2026 -0600

    feat(reservations): implement reservation lifecycle
    
    Add server-priced reservations with required deposits, cancellation refunds, linked check-in, and scheduled no-show processing.

[33mcommit 5fcc0d24b106052a9584aa227014c280b31c8986[m
Merge: 0b60a9a e3ebcf1
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Thu Dec 17 17:15:37 2026 -0600

    Merge pull request #50 from SevennStack/fix/caja-api-frontend
    
    fix: unblock cash and room board APIs

[33mcommit e3ebcf161ff88dc997458476d70670ff24448ad3[m[33m ([m[1;31morigin/fix/caja-api-frontend[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 17:10:48 2026 -0600

    fix: unblock cash and room board APIs
    
    Seed staff shifts, expose cash summary and shift lookup, and return masked stay data with reservation expiry.

[33mcommit 0b60a9ae71893e5d2c1b93ffc26e6ff598e7db7b[m
Merge: 05aa777 73c132e
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Thu Dec 17 16:38:12 2026 -0600

    Merge pull request #49 from SevennStack/feature/hu-04-02-registrar-pago
    
    feat(billing): registrar pagos de cargos y reservas

[33mcommit 73c132e507c4c02447ce94d2ed0ca4ffd224e36f[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 16:34:41 2026 -0600

    feat(billing): record and void payments

[33mcommit 05aa777fe9f1a110ff7a23baa09efe0a96360902[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Thu Dec 17 16:11:56 2026 -0600

    docs: align room board handoff with integrated backend

[33mcommit ec54f1c01fd1b3711d22c488c64f953468a13e3a[m
Merge: 8ca6e63 8bfa213
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Thu Dec 17 16:09:12 2026 -0600

    Merge branch 'feature/live-room-board' into develop

[33mcommit 8ca6e63f3099fe533a7e7b826a4f53a54b81ef67[m
Merge: c6f87c8 e2bbf00
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Thu Dec 17 16:09:12 2026 -0600

    Merge branch 'feature/inventory-management' into develop

[33mcommit 8bfa2136d1bc854b7af852c61e3edb3ada41e5d3[m[33m ([m[1;31morigin/feature/live-room-board[m[33m)[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Thu Dec 17 16:09:11 2026 -0600

    feat(rooms): stream branch-scoped real-time room board updates

[33mcommit e2bbf00d51777b27d5090e633c24d3583e919233[m[33m ([m[1;31morigin/feature/inventory-management[m[33m)[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Thu Dec 17 15:49:41 2026 -0600

    feat(inventory): manage stock entries and low-stock alerts

[33mcommit c6f87c8daf05eb703878b323d90092303c2a1b4d[m
Merge: ba64c14 4830029
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Thu Dec 17 13:25:25 2026 -0600

    Merge pull request #48 from SevennStack/feature/hu-04-03-gestionar-caja
    
    feat(billing): manage cash register shifts

[33mcommit 48300292dd881c850bad0ffbeeb413e8fd2e09f0[m[33m ([m[1;31morigin/feature/hu-04-03-gestionar-caja[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 13:22:44 2026 -0600

    fix(db): avoid duplicate Flyway migration version
    
    Move payment method seed to V19 because develop already contains V17 and V18.

[33mcommit 5238aa5280b1a7d6c372f1aa1e3d67712535f7e4[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 13:08:35 2026 -0600

    feat(billing): manage cash register shifts
    
    Add branch-scoped cash register opening, paginated queries, cash
    reconciliation, closing, and manager-only reopening with audit history.
    Seed initial payment method codes.

[33mcommit ba64c143dca42636df3d27a31471a9572fd7bdcc[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Thu Dec 17 12:21:19 2026 -0600

    add migration V17 operational rules and V18 settings and dashboard

[33mcommit 1a76f41b1342dee84b8a1928a519acad496a7143[m
Merge: e1f26b0 ef5327b
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Thu Dec 17 03:52:18 2026 -0600

    Merge pull request #47 from SevennStack/feature/hu-02-01-registrar-entrada
    
    feat(stays): register check-in with historical pricing snapshot

[33mcommit e1f26b09aec6a417bf557b95393fe172b686aaed[m
Merge: 2c88c2c 54235cf
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Thu Dec 17 03:51:41 2026 -0600

    Merge pull request #46 from SevennStack/feature/hu-04-01-calcular-tarifa
    
    feat(config): externalize pricing and reservation rules

[33mcommit ef5327b0bef2a436119b0aa5d90ab882a624e54e[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 03:48:14 2026 -0600

    feat(stays): register check-in with historical pricing snapshot
    
    Add transactional customer resolution, room assignment, stay persistence, audit actor context, and the check-in API contract.

[33mcommit 54235cf1f8daa1eedc1627c9683c720e6033917e[m[33m ([m[1;31morigin/feature/hu-04-01-calcular-tarifa[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Thu Dec 17 03:42:52 2026 -0600

    feat(config): externalize pricing and reservation rules
    
    Seed configurable pricing and reservation settings and read them from system_configuration instead of embedding business values in Java.

[33mcommit 2c88c2c5885fe06a491615c01bf8f151b3c3a7bf[m
Merge: d4b0092 2452d5f
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Wed Dec 16 19:32:54 2026 -0600

    Merge pull request #44 from SevennStack/feature/hu-04-01-calcular-tarifa
    
    feat(billing): create discounted stay charges

[33mcommit d4b00928c71849205089ef6a234a5b87e9d9c4a1[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Wed Dec 16 19:30:05 2026 -0600

    add migration V14 housekeeping and V15 audit

[33mcommit 2452d5f503b8d5bee741fd743263c23d70ad123d[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Wed Dec 16 18:59:44 2026 -0600

    feat(billing): create discounted stay charges
    
    Add an internaluse case to calculate and and persist stay charges using historical pricing and monthly visit discount settings. Include JDBC persistence, receipt generation, integration tests and checkout guidance.

[33mcommit 84953a7ed7a66ca6e651a27e9c32436fb9c5b473[m
Merge: 523b13e cf26b70
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Wed Dec 16 02:28:30 2026 -0600

    Merge pull request #43 from SevennStack/feature/hu-04-01-calcular-tarifa
    
    feat(db): add global monthly visit discount settings

[33mcommit cf26b7055b1846f422d53b4e290ab9006bc828cf[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Wed Dec 16 02:14:23 2026 -0600

    feat(db): add global monthly visit discount settings
    
    Create system_configuration and seed the monthly visit threshold (5) and discount percentage (10). Add integration coverage for the seeded settings and unique configuration keys.

[33mcommit 523b13ef2cc2fe968437a5539c014b94a54a08c6[m
Merge: 6355a55 95e6ec2
Author: Dónavin Tzunún <85457420+NaviM02@users.noreply.github.com>
Date:   Wed Dec 16 00:51:38 2026 -0600

    Merge pull request #42 from SevennStack/feature/6-hu-01-03-gestionar-tarifas
    
    Complete rate management with paginated catalog and room type pricing

[33mcommit 6355a5522dc2457b8ce64bc7cd40c8408b2e9303[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Tue Dec 15 21:27:11 2026 -0600

    add migrations products and inventory

[33mcommit 95e6ec2ee82b4221ba678b03f53645128b79e905[m[33m ([m[1;31morigin/feature/6-hu-01-03-gestionar-tarifas[m[33m)[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Tue Dec 15 20:58:34 2026 -0600

    Complete rate management with paginated catalog and room type pricing

[33mcommit 9040301b7ade4e118a2fd3ec1420fb9d341bd540[m
Merge: 7eb78ab b87e1e8
Author: Dónavin Tzunún <85457420+NaviM02@users.noreply.github.com>
Date:   Tue Dec 15 20:39:57 2026 -0600

    Merge pull request #41 from SevennStack/feature/4-hu-01-01-gestionar-sucursales
    
    Feature/4 hu 01 01 gestionar sucursales

[33mcommit b87e1e8ba646ebf976a14db20a26262e1f5ede9d[m[33m ([m[1;31morigin/feature/4-hu-01-01-gestionar-sucursales[m[33m)[m
Merge: c174bf9 7eb78ab
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Tue Dec 15 20:03:50 2026 -0600

    Merge remote-tracking branch 'origin/develop' into feature/4-hu-01-01-gestionar-sucursales

[33mcommit c174bf93f05f96a783c4260b7f10114fb3e2c0e3[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Tue Dec 15 20:03:15 2026 -0600

    Add branch management with paginated queries and administrator permissions

[33mcommit 7eb78abd786787c63e208feb68b0ad23201b8691[m
Merge: 1095643 67334a0
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Tue Dec 15 14:02:39 2026 -0600

    Merge pull request #40 from SevennStack/feature/hu-04-01-calcular-tarifa
    
    feat(pricing): implement HU-04-01 price quotes

[33mcommit 67334a090ccbb35d9b1e68f259bf032b50a0a6ae[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Tue Dec 15 13:56:13 2026 -0600

    feat(pricing): implement HU-04-01 price quotes
    
    Co-authored-by: Junie <junie@jetbrains.com>

[33mcommit 10956433025b91c41e43c9809e9e2047efee4999[m
Merge: a67921f 3e24da2
Author: Dónavin Tzunún <85457420+NaviM02@users.noreply.github.com>
Date:   Mon Dec 14 01:32:35 2026 -0600

    Merge pull request #31 from SevennStack/feature/user-management
    
    Add user management with paginated filters and administrator permissions

[33mcommit 3e24da2b60d6f0ee4c0203b4669d513324a54b2e[m[33m ([m[1;31morigin/feature/user-management[m[33m)[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Mon Dec 14 01:26:26 2026 -0600

    Add user management with paginated filters and administrator permissions

[33mcommit a67921fe0ce301f70c1e796cfeda906d59a48146[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Mon Dec 14 01:04:47 2026 -0600

    Fix room catalog migration version conflict

[33mcommit 59a9e735b3b97b336e456583047405fc5caa49a1[m
Merge: 712084c 75eb851
Author: Dónavin Tzunún <85457420+NaviM02@users.noreply.github.com>
Date:   Mon Dec 14 00:56:38 2026 -0600

    Merge pull request #30 from SevennStack/feature/5-hu-01-02-gestionar-habitaciones
    
    Feature/5 hu 01 02 gestionar habitaciones

[33mcommit 75eb8515b720c0e529ab6f353a2af32da51d3ade[m[33m ([m[1;31morigin/feature/5-hu-01-02-gestionar-habitaciones[m[33m)[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Mon Dec 14 00:49:13 2026 -0600

    Document pagination, repository and error conventions

[33mcommit a4ed7c86e68a23014545f229e6896a793e3a4d05[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Mon Dec 14 00:49:13 2026 -0600

    Add room management with paginated queries and role permissions

[33mcommit 712084c1e7a279feebcccb86cb7936cfc7c69c35[m
Merge: 100761f 95dc5b6
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Sun Dec 13 23:38:22 2026 -0600

    merge feature/script

[33mcommit 95dc5b6ff8a37481b93fabe0a94ba915d0af0548[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Sun Dec 13 23:35:14 2026 -0600

    add migration V7 and V8

[33mcommit 100761fd1be8f9daddd0ebab055281dff737a400[m
Merge: a62228d 63e05f4
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Sun Dec 13 21:33:14 2026 -0600

    Merge remote-tracking branch 'origin/feature/script' into develop

[33mcommit a62228d18bd6d95d4e7c02a2eea1e109a0dfbaab[m
Merge: ad6b0b3 6de714a
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Sun Dec 13 13:49:47 2026 -0600

    Merge pull request #2 from SevennStack/feature/price-calculation
    
    Make pricing surcharge days configurable

[33mcommit 6de714aa9d2d9758de21404bd2393258c90ac82d[m[33m ([m[1;31morigin/feature/price-calculation[m[33m)[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Sun Dec 13 13:49:31 2026 -0600

    Make surcharge days configurable

[33mcommit 63e05f409269f72c8f9167623b36c4a24e782de2[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Sun Dec 13 11:00:29 2026 -0600

    customer_checkout

[33mcommit ad6b0b31655b255c4437799093f053b356a7b868[m
Merge: a28256b dadff56
Author: Jbrod5 <100708345+Jbrod5@users.noreply.github.com>
Date:   Sun Dec 13 01:55:47 2026 -0600

    Merge pull request #1 from SevennStack/feature/price-calculation
    
    Implementar cálculo de precios de estancias

[33mcommit dadff562ae2fc9c7d00d4b1dff0e57914c50f565[m
Author: Jbrod5 <jorgebravo202131782@cunoc.edu.gt>
Date:   Sun Dec 13 01:55:15 2026 -0600

    Add stay price calculation

[33mcommit 9a6156d4ef4584af7dba75d8f2c675ccec0c8e71[m
Merge: 8582b6d a28256b
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Sun Dec 13 01:07:09 2026 -0600

    v5__rooms_and_rates

[33mcommit 8582b6dca8e8a03b5e87eb27289aa4b5b210eb41[m
Merge: 7434b1e 089d5df
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Sun Dec 13 00:47:24 2026 -0600

    merge develop

[33mcommit a28256b40c403008cb4f4289fe11bd360a0b1320[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Sat Dec 12 19:16:08 2026 -0600

    Store Spanish role names and expose them in the API

[33mcommit abcc79abc635a99e9faf07c5bec67d73bef0bf6d[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Sat Dec 12 19:01:56 2026 -0600

    Add Docker development setup, OpenAPI docs and English database schema

[33mcommit 089d5df96ba9ace8483711024ffd52ec0f28d969[m
Author: Dónavin Tzunun <tzunundonavin@gmail.com>
Date:   Sat Dec 12 02:07:04 2026 -0600

    Initialize backend configuration and authentication

[33mcommit 7434b1ed93de24ed14d7a65bc418c8995f456e1b[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Sat Dec 12 00:22:19 2026 -0600

    sesion

[33mcommit d53183682e659fd4d68731d5f1d231f710841fd9[m
Author: MarcoChiche <marcopoolchichesapon@gmail.com>
Date:   Sat Dec 12 00:15:54 2026 -0600

    creacion del script sql

[33mcommit d02476509ef6036952578673212bd76a48874dcb[m[33m ([m[1;32mmain[m[33m)[m
Author: Carlos López <128768356+CarlosL62@users.noreply.github.com>
Date:   Fri Dec 11 13:35:50 2026 -0600

    Initial commit
