package com.nmin.Identity_service.infrastructure.config;

import com.nmin.Identity_service.application.auth.command.BootstrapAdminCommand;
import com.nmin.Identity_service.application.auth.usecase.BootstrapAdminUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    private static final String HASH = "$2b$12$abcdefghijklmnopqrstuuabcdefghijklmnopqrstuvwxyz01234";

    @Mock
    BootstrapAdminUseCase useCase;

    private AdminBootstrapRunner runner(String email, String hash, String displayName) {
        AdminBootstrapProperties props = new AdminBootstrapProperties();
        props.setEmail(email);
        props.setPasswordHash(hash);
        props.setDisplayName(displayName);
        return new AdminBootstrapRunner(props, useCase);
    }

    private void run(AdminBootstrapRunner runner) {
        runner.run(new DefaultApplicationArguments());
    }

    @Test
    void skips_when_email_and_hash_are_both_empty() {
        run(runner("", "", "Admin"));
        run(runner(null, "  ", "Admin"));

        verifyNoInteractions(useCase);
    }

    @Test
    void fails_when_only_the_email_is_set() {
        assertThatThrownBy(() -> run(runner("root@example.com", "", "Admin")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("together");
        verifyNoInteractions(useCase);
    }

    @Test
    void fails_when_only_the_hash_is_set() {
        assertThatThrownBy(() -> run(runner("", HASH, "Admin")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("together");
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SecurePass1!",
            "$1$abcdefgh$abcdefghijklmnopqrstuv",
            "$2a$12$tooshort",
            "$2x$12$abcdefghijklmnopqrstuuabcdefghijklmnopqrstuvwxyz01234",
            "$2a$1$abcdefghijklmnopqrstuuabcdefghijklmnopqrstuvwxyz01234"})
    void fails_fast_on_a_value_that_is_not_a_bcrypt_hash_without_echoing_it(String bad) {
        assertThatThrownBy(() -> run(runner("root@example.com", bad, "Admin")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BCrypt")
                .message().doesNotContain(bad);
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(strings = {"$2a$12$", "$2b$12$", "$2y$10$"})
    void accepts_2a_2b_and_2y_prefixes(String prefix) {
        String hash = prefix + HASH.substring(7);
        run(runner(" root@example.com ", hash, " Root "));

        ArgumentCaptor<BootstrapAdminCommand> captor = ArgumentCaptor.forClass(BootstrapAdminCommand.class);
        verify(useCase).execute(captor.capture());
        assertThat(captor.getValue().email()).isEqualTo("root@example.com");
        assertThat(captor.getValue().passwordHash()).isEqualTo(hash);
        assertThat(captor.getValue().displayName()).isEqualTo("Root");
    }

    @Test
    void falls_back_to_default_display_name_when_blank() {
        run(runner("root@example.com", HASH, ""));

        ArgumentCaptor<BootstrapAdminCommand> captor = ArgumentCaptor.forClass(BootstrapAdminCommand.class);
        verify(useCase).execute(captor.capture());
        assertThat(captor.getValue().displayName()).isEqualTo("Admin");
    }

    @Test
    void properties_toString_hides_secrets() {
        AdminBootstrapProperties props = new AdminBootstrapProperties();
        props.setEmail("root@example.com");
        props.setPasswordHash(HASH);
        assertThat(props.toString()).doesNotContain(HASH).doesNotContain("root@example.com");
    }
}
