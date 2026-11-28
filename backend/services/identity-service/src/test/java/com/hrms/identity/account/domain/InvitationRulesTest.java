package com.hrms.identity.account.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InvitationRulesTest {

    static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    @Test
    void anInvitationExpires() {
        var invitation = new UserInvitation(UUID.randomUUID(), "h".repeat(64), NOW.plus(Duration.ofHours(72)));
        assertThat(invitation.isUsable(NOW)).isTrue();
        assertThat(invitation.isUsable(NOW.plus(Duration.ofHours(72)))).isFalse();
        assertThatThrownBy(() -> invitation.accept(NOW.plus(Duration.ofDays(4))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anInvitationIsUsedOnceAndCanBeReplaced() {
        var used = new UserInvitation(UUID.randomUUID(), "a".repeat(64), NOW.plusSeconds(60));
        used.accept(NOW);
        assertThat(used.isUsable(NOW)).isFalse();
        used.revoke(NOW);
        assertThat(used.getRevokedAt()).as("accepted invitations stay accepted").isNull();

        var replaced = new UserInvitation(UUID.randomUUID(), "b".repeat(64), NOW.plusSeconds(60));
        replaced.revoke(NOW);
        assertThat(replaced.isUsable(NOW)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Harbour-Lights-42", "correct horse battery 9", "Ünïcødé-pässwörd-7"})
    void acceptsLongPasswordsWithALetterAndADigit(String password) {
        assertThat(PasswordPolicy.violations(password, "meera@umbrella.in", "Meera Iyer")).isEmpty();
    }

    @Test
    void explainsWhatIsWrong() {
        assertThat(PasswordPolicy.violations("", "a@b.in", "A")).containsExactly("Enter a password.");
        assertThat(PasswordPolicy.violations("Short1", "a@b.in", "A")).contains("Use at least 10 characters.");
        assertThat(PasswordPolicy.violations("onlyletterslong", "a@b.in", "A"))
                .contains("Include at least one letter and one digit.");
        assertThat(PasswordPolicy.violations("Password123", "a@b.in", "A")).contains("This password is too easy to guess.");
        assertThat(PasswordPolicy.violations("aaaaaaaaaa11", "a@b.in", "A")).contains("This password is too easy to guess.");
        assertThat(PasswordPolicy.violations("meera-2026-x", "meera@umbrella.in", "M"))
                .contains("Do not use your email address or name in the password.");
        assertThat(PasswordPolicy.violations("xx-iyer-2026", "m@u.in", "Meera Iyer"))
                .contains("Do not use your email address or name in the password.");
    }

    @Test
    void rejectsPasswordsBcryptWouldTruncate() {
        assertThat(PasswordPolicy.violations("a1" + "x".repeat(71), "a@b.in", "A")).contains("Use at most 72 characters.");
        // 25 three-byte characters = 75 bytes, though only 27 characters long
        assertThat(PasswordPolicy.violations("a1" + "€".repeat(25), "a@b.in", "A")).contains("Use at most 72 characters.");
    }
}
