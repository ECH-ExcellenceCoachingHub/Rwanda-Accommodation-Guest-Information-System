package rw.ragis.shared.ratelimit;

/**
 * Limits how often one caller may perform a sensitive operation (for example looking up guests by
 * document), to slow down enumeration and scraping by a compromised or misused staff account.
 * Policies are named and configured under {@code ragis.rate-limit.policies}.
 */
public interface RateLimiter {

    /**
     * Counts one attempt for {@code subjectKey} under the named policy.
     *
     * @param policy     configured policy name, e.g. {@code guest-lookup}
     * @param subjectKey who is limited, e.g. user subject and facility id; hashed before storage
     * @throws RateLimitedException when the limit for the current window is exceeded
     */
    void acquire(String policy, String subjectKey);
}
