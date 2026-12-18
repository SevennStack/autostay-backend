package qa;

class Controller {
    // ruleid: autostay.token-in-query-param
    public String a(@RequestParam String token) { return "x"; }

    // ruleid: autostay.token-in-query-param
    public String b(@RequestParam(name = "access_token") String accessToken) { return "x"; }

    // ok: autostay.token-in-query-param
    public String c(@RequestParam(required = false) String branchId) { return "x"; }
}
