package com.mltracker.app.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@Controller
public class SdkGuideController {

    /** Keep in sync with python-sdk/pyproject.toml. */
    static final String SDK_VERSION = "0.1.0";

    @GetMapping("/sdk")
    public String guide(Model model) {

        model.addAttribute("nav", "sdk");
        model.addAttribute("crumbs", List.of(
            Crumb.link("Workspace", "/overview"),
            Crumb.current("Python SDK guide")
        ));
        model.addAttribute("sdkVersion", SDK_VERSION);
        model.addAttribute(
            "baseUrl",
            ServletUriComponentsBuilder.fromCurrentContextPath()
                .build()
                .toUriString()
        );

        return "sdk";
    }
}
