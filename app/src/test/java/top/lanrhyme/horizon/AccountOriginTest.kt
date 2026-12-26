package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class AccountOriginTest {
    @Test fun skipsOldAuthorizationAndCallbackTabs() {
        assertTrue("https://accounts.firefox.com/authorization?state=test".isAccountFlow())
        assertTrue("https://accounts.firefox.com:443/oauth/success/client?code=test".isAccountFlow())
        assertTrue("https://ACCOUNTS.FIREFOX.COM/authorization/#fragment".isAccountFlow())
    }

    @Test fun keepsOrdinaryPages() {
        assertFalse("https://accounts.firefox.com/settings".isAccountFlow())
        assertFalse("https://example.org/authorization?state=x".isAccountFlow())
        assertFalse("https://accounts.firefox.com.example.org/oauth/success/client".isAccountFlow())
    }

    @Test fun allowsOnlyAccountHttpsOrigin() {
        assertTrue(AccountOrigin.trusted("https://accounts.firefox.com/authorization?state=test"))
        assertTrue(AccountOrigin.trusted("https://accounts.firefox.com:443/oauth/success/client"))
        listOf(
            "http://accounts.firefox.com", "https://accounts.firefox.com:8080",
            "https://accounts.firefox.com.example.com", "https://accounts.firefox.com@example.com",
            "https://example.com@accounts.firefox.com", "horizon://fxa-callback", "about:blank",
            "//accounts.firefox.com", "https://accounts.firefox.com\\@example.com", "not a URI"
        ).forEach { assertFalse(it, AccountOrigin.trusted(it)) }
    }
}
