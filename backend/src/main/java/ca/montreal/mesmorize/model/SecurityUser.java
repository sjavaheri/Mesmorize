package ca.montreal.mesmorize.model;

import ca.montreal.mesmorize.configuration.Authority;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * The logged-in user as Spring Security sees it, made from an {@link Account}.
 *
 * <p>It copies the username, password hash and authorities instead of keeping the {@code Account}, because it is
 * stored in the login session: the session must not hold a database entity. After a login Spring Security calls
 * {@link #eraseCredentials()}, so the password hash isn't stored in the session either.
 */
public class SecurityUser implements UserDetails, CredentialsContainer {

    private final String username;
    private String password;
    private final List<SimpleGrantedAuthority> authorities;

    public SecurityUser(Account account) {
        this.username = account.getUsername();
        this.password = account.getPassword();
        this.authorities = new ArrayList<SimpleGrantedAuthority>();
        for (Authority authority : account.getAuthorities()) {
            this.authorities.add(new SimpleGrantedAuthority(authority.toString()));
        }
    }

    /**
     * Returns the account's authorities, such as {@code User}, which endpoints check with
     * {@code @PreAuthorize("hasAuthority('User')")}
     *
     * @return the authorities of the account
     */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    /** Forgets the password hash once the password has been checked */
    @Override
    public void eraseCredentials() {
        password = null;
    }
}
