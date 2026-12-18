package qa.controller;

class Sample {
    // ruleid: autostay.requestbody-without-valid
    public String unvalidated(@RequestBody Dto request) { return "x"; }

    // ruleid: autostay.requestbody-without-valid
    public String unvalidatedModel(@ModelAttribute Filters filters) { return "x"; }

    // ok: autostay.requestbody-without-valid
    public String validated(@Valid @RequestBody Dto request) { return "x"; }

    // ok: autostay.requestbody-without-valid
    public String validatedOtherOrder(@RequestBody @Valid Dto request) { return "x"; }

    // ok: autostay.requestbody-without-valid
    public String optionalBody(@Valid @RequestBody(required = false) Dto request) { return "x"; }

    // ok: autostay.requestbody-without-valid
    public String validatedModel(@Valid @ModelAttribute Filters filters) { return "x"; }
}
