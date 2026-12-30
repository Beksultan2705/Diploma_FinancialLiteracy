package kg.aiu.smartjars.service;

import org.junit.Test;
import static org.junit.Assert.*;

public class MerchantRuleManagerTest {

    private static String key(String raw) {
        return MerchantRuleManager.extractMerchantKey(PiiSanitizer.sanitize(raw));
    }

    @Test
    public void testServiceWordsAreNotMerchantKeys() {
        assertNull(MerchantRuleManager.extractMerchantKey("Pokupka 450 KGS, [PERSON] Karta [CARD]. [BALANCE]"));
        assertEquals("spar", key("Pokupka 450 KGS, SPAR. Karta *4821. Ostatok: 2300 KGS"));
    }

    @Test
    public void testSameMerchantGivesSameKeyAcrossFormats() {
        assertEquals("globus", key("Pokupka 450 KGS, Globus. Karta *4821. Ostatok: 2300 KGS"));
        assertEquals("globus", key("Oplata 450 KGS. Globus"));
    }
}
