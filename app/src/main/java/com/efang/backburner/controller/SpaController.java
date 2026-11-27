package com.efang.backburner.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// The page routes itself, so a refresh or a shared /m/... link gets the same index.html
@Controller
public class SpaController {

    @GetMapping({"/m/{member}", "/m/{member}/**"})
    public String page() {
        return "forward:/index.html";
    }
}
