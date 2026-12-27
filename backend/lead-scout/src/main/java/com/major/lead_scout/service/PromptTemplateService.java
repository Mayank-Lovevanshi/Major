package com.major.lead_scout.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Service
public class PromptTemplateService {
    public Prompt render(String name, String evidenceJson, String strategyJson) {
        String version = "v1";
        String directory = "prompts/" + version + "/" + name;
        String system = read(directory + ".system.txt");
        String user = read(directory + ".user.txt");
        if (!user.contains("{{evidence}}")) {
            throw new IllegalStateException("Prompt template is missing its evidence placeholder: " + name);
        }
        return new Prompt(version, system, user.replace("{{evidence}}", evidenceJson)
                .replace("{{strategy}}", strategyJson == null ? "" : strategyJson));
    }

    private String read(String path) {
        try (var input = new ClassPathResource(path).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load prompt template: " + path, exception);
        }
    }

    public record Prompt(String version, String system, String user) {}
}
