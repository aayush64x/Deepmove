package app.deepmove.drills;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

// The built-in drills, read once from resources/drills/drills.json, in the file's order.
@Component
public class DrillCatalog {

    static final String RESOURCE = "drills/drills.json";

    private final List<Drill> drills;

    public DrillCatalog() {
        try (InputStream json = new ClassPathResource(RESOURCE).getInputStream()) {
            drills = List.copyOf(JsonMapper.builder().build().readValue(json, new TypeReference<List<Drill>>() {
            }));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + RESOURCE, e);
        }
    }

    public List<Drill> all() {
        return drills;
    }

    public Optional<Drill> find(String id) {
        return drills.stream().filter(drill -> drill.id().equals(id)).findFirst();
    }
}
