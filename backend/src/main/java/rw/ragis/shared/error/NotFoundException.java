package rw.ragis.shared.error;

import org.springframework.http.HttpStatus;

/**
 * The resource does not exist <em>or</em> lies outside the caller's access scope. Both cases
 * deliberately produce the same response so that scope boundaries do not leak existence.
 */
public class NotFoundException extends RagisException {

    public NotFoundException(String resourceType) {
        super(code(resourceType), "The requested " + resourceType + " was not found.");
    }

    /** "room category" -> "room-category.not-found": codes are stable, URI-safe identifiers. */
    static String code(String resourceType) {
        String slug = resourceType.strip().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return (slug.isEmpty() ? "resource" : slug) + ".not-found";
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.NOT_FOUND;
    }
}
