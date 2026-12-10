package rw.ragis;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * The OpenAPI document names schemas by simple class name, so two request or response types with
 * the same name in different modules would silently merge into one schema (and a wrong client).
 */
class ApiSchemaNamesTest {

    @Test
    void requestAndResponseTypesHaveUniqueSimpleNames() throws IOException {
        Resource[] classes = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:rw/ragis/**/internal/web/*.class");
        Map<String, List<String>> byName = new HashMap<>();
        for (Resource r : classes) {
            String file = r.getFilename();
            if (file == null || !file.contains("$")) {
                continue;
            }
            String simple = file.substring(file.lastIndexOf('$') + 1, file.length() - ".class".length());
            if (simple.matches("[A-Z][A-Za-z0-9]*(View|Request|Dto|Ref)")) {
                byName.computeIfAbsent(simple, k -> new java.util.ArrayList<>()).add(file);
            }
        }
        assertThat(byName).isNotEmpty();
        Map<String, List<String>> duplicates = byName.entrySet().stream().filter(e -> e.getValue().size() > 1)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        assertThat(duplicates).as("API types sharing a simple name").isEmpty();
    }
}
