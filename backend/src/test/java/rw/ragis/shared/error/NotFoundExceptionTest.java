package rw.ragis.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;

class NotFoundExceptionTest {

    @Test
    void codesAreUriSafeForMultiWordResources() {
        assertThat(new NotFoundException("room category").code()).isEqualTo("room-category.not-found");
        assertThat(new NotFoundException("registration link").code()).isEqualTo("registration-link.not-found");
        assertThat(new NotFoundException("facility").code()).isEqualTo("facility.not-found");
        assertThat(new NotFoundException("  ").code()).isEqualTo("resource.not-found");
        assertThat(URI.create("urn:ragis:problem:" + new NotFoundException("room category").code())).isNotNull();
        assertThat(new NotFoundException("room category").getMessage()).isEqualTo("The requested room category was not found.");
    }
}
