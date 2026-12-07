package br.com.tr.personal_finance_api.interfaces.controller;

import br.com.tr.personal_finance_api.application.service.XssService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/xss")
@RequiredArgsConstructor
public class XssTestController {

    // Explicit HTML with a fixed charset: the demos behave the same in every client
    // instead of depending on content negotiation.
    private static final String HTML_UTF8 = "text/html;charset=UTF-8";

    private final XssService xssService;

    // REFLECTED XSS

    @GetMapping(value = "/reflect/vulnerable", produces = HTML_UTF8)
    public String reflectVulnerable(@RequestParam String input) {
        return xssService.reflectVulnerable(input);
    }

    @GetMapping(value = "/reflect/secure", produces = HTML_UTF8)
    public String reflectSecure(@RequestParam String input) {
        return xssService.reflectSecure(input);
    }

    // STORED XSS (simulado)

    @PostMapping(value = "/store/vulnerable", produces = HTML_UTF8)
    public String storeVulnerable(@RequestBody String input) {
        return xssService.storeVulnerable(input);
    }

    @PostMapping(value = "/store/secure", produces = HTML_UTF8)
    public String storeSecure(@RequestBody String input) {
        return xssService.storeSecure(input);
    }
}