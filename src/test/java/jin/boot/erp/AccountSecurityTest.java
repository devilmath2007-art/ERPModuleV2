package jin.boot.erp;

import jin.boot.erp.entity.Account;
import jin.boot.erp.repository.AccountRepository;
import jin.boot.erp.repository.AccountPermissionRepository;
import jin.boot.erp.security.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.authentication.*;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountSecurityTest {
    AccountRepository repository = mock(AccountRepository.class);
    AccountPermissionRepository permissions = mock(AccountPermissionRepository.class);
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    String password = java.util.UUID.randomUUID().toString();

    @Test void allRolesUseAccountHashAndDisabledAccountsCannotAuthenticate() {
        for (String role : new String[]{"DEVELOPER", "OPERATOR", "USER"}) {
            var account = new Account();
            account.setUsername("test"); account.setPassword(encoder.encode(password));
            account.setRole(role); account.setEnabled(true);
            when(repository.findByUsername("test")).thenReturn(Optional.of(account));
            var service = new CustomUserDetailsService(repository, permissions);
            var provider = new org.springframework.security.authentication.dao.DaoAuthenticationProvider(service);
            provider.setPasswordEncoder(encoder);
            var authenticated = provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("test", password));
            assertThat(authenticated.getAuthorities()).extracting("authority").contains("ROLE_" + role);
            assertThatThrownBy(() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("test", "wrong")))
                    .isInstanceOf(BadCredentialsException.class);
            account.setEnabled(false);
            assertThatThrownBy(() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("test", password)))
                    .isInstanceOf(DisabledException.class);
        }
        assertThatThrownBy(() -> new CustomUserDetailsService(repository, permissions).loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test void initializerCreatesOnlyOneDeveloperWithBcryptAndDoesNotOverwriteAccounts() {
        var initializer = new DeveloperAccountInitializer(repository, encoder, "devil2026", password);
        initializer.run(new DefaultApplicationArguments());
        var saved = org.mockito.ArgumentCaptor.forClass(Account.class);
        verify(repository).save(saved.capture());
        var account = saved.getValue();
        assertThat(account.getUsername()).isEqualTo("devil2026");
        assertThat(account.getRole()).isEqualTo("DEVELOPER");
        assertThat(account.isEnabled()).isTrue();
        assertThat(account.getPassword().startsWith("$2a$")).isTrue();
        assertThat(encoder.matches(password, account.getPassword())).isTrue();
        clearInvocations(repository);
        when(repository.count()).thenReturn(1L);
        initializer.run(new DefaultApplicationArguments());
        verify(repository, never()).save(any());
    }

    @Test void initializerRejectsMissingCredentialsWithoutSaving() {
        assertThatThrownBy(() -> new DeveloperAccountInitializer(repository, encoder, "", "")
                .run(new DefaultApplicationArguments())).isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
    }
}
