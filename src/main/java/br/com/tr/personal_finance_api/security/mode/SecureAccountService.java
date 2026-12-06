package br.com.tr.personal_finance_api.security.mode;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SecureAccountService {

    private final JdbcTemplate jdbcTemplate;

    public List<Map<String, Object>> findAccountByNumber(String accountNumber, UUID userId) {

        // Prepared statement (no SQL injection), restricted to the caller's own
        // accounts and to an explicit column list instead of SELECT *.
        String sql = "SELECT id, account_number, balance, currency, "
                + "CAST(status AS text) AS status "
                + "FROM accounts WHERE account_number = ? AND user_id = ?";

        return jdbcTemplate.queryForList(sql, accountNumber, userId);
    }
}