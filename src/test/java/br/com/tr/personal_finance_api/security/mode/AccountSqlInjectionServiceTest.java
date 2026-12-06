package br.com.tr.personal_finance_api.security.mode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AccountSqlInjectionServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private SecureAccountService secureAccountService;

    @Test
    void secureServiceShouldUseParameterizedQueryScopedToOwner() {
        String accountNumber = "ACC-001";
        UUID userId = UUID.randomUUID();

        secureAccountService.findAccountByNumber(accountNumber, userId);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);

        verify(jdbcTemplate).queryForList(
                sql.capture(),
                eq(accountNumber),
                eq(userId)
        );

        assertTrue(sql.getValue().contains("account_number = ?"));
        assertTrue(sql.getValue().contains("user_id = ?"));
        assertFalse(sql.getValue().contains("*"));
        assertFalse(sql.getValue().contains(accountNumber));
    }

    @Test
    void vulnerableServiceShouldConcatenateAccountNumberIntoQuery() {
        VulnerableAccountService vulnerableAccountService =
                new VulnerableAccountService(jdbcTemplate);

        String accountNumber = "ACC-001";

        vulnerableAccountService.findAccountByNumber(accountNumber);

        verify(jdbcTemplate).queryForList(
                "SELECT * FROM accounts WHERE account_number = 'ACC-001'"
        );
    }
}