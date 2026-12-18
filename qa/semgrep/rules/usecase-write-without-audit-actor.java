package qa.application.usecase;

class PricingUseCase {
    // ruleid: autostay.usecase-write-without-audit-actor
    @Transactional
    public Rates saveRates(Actor actor, Changes changes) {
        repository.save(changes);
        return null;
    }

    // ok: autostay.usecase-write-without-audit-actor
    @Transactional
    public Payment voidPayment(Actor actor, int id) {
        auditUserContext.setCurrentUser(actor.userId());
        repository.voidPayment(id);
        return null;
    }

    // ok: autostay.usecase-write-without-audit-actor
    @Transactional
    public Money net(Actor actor, int id) {
        return payment.amount().setScale(2).subtract(other);
    }

    // ok: autostay.usecase-write-without-audit-actor
    @Transactional
    public Task start(Actor actor, int id) {
        task.start(actor);
        return task;
    }

    // ok: autostay.usecase-write-without-audit-actor
    @Transactional
    public Payment find(Actor actor, int id) {
        return repository.findById(id);
    }
}
