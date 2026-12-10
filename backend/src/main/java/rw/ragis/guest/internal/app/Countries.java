package rw.ragis.guest.internal.app;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** ISO 3166-1 alpha-3 country codes and English names, from the JDK's ISO data. */
@Component
public class Countries {

    public record Country(String code, String name) {
    }

    private final Map<String, Country> byCode;
    private final List<Country> sorted;

    Countries() {
        this.byCode = Stream.of(Locale.getISOCountries())
                .map(alpha2 -> Locale.of("", alpha2))
                .map(l -> new Country(l.getISO3Country(), l.getDisplayCountry(Locale.ENGLISH)))
                .filter(c -> c.code().length() == 3)
                .collect(Collectors.toUnmodifiableMap(Country::code, c -> c, (a, b) -> a));
        this.sorted = byCode.values().stream().sorted(Comparator.comparing(Country::name)).toList();
    }

    public boolean isKnown(String code) {
        return code != null && byCode.containsKey(code);
    }

    public Optional<String> name(String code) {
        return Optional.ofNullable(byCode.get(code)).map(Country::name);
    }

    public List<Country> all() {
        return sorted;
    }
}
