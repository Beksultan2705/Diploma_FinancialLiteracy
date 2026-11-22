package kg.aiu.smartjars.service;

import org.junit.Test;
import static org.junit.Assert.*;

public class PiiSanitizerTest {

    @Test
    public void testMbankPurchaseSanitization() {
        String raw = "Pokupka 450 KGS, Globus. Karta *4821. Ostatok: 2300.50 KGS";
        String expected = "Pokupka 450 KGS, Globus. Karta [CARD]";
        assertEquals(expected, PiiSanitizer.sanitize(raw));
    }

    @Test
    public void testBakaiP2PTransferSanitization() {
        String raw = "Perevod 1500 KGS dlya Asan A. Uspeshno. Balans: 12000 KGS";
        String expected = "Perevod 1500 KGS dlya [PERSON]. Uspeshno";
        assertEquals(expected, PiiSanitizer.sanitize(raw));
    }

    @Test
    public void testOptimaTransactionSanitization() {
        String raw = "Spisanie: 120.00 KGS, Yandex Go. Dostupno: 5400 KGS";
        String expected = "Spisanie: 120.00 KGS, Yandex Go";
        assertEquals(expected, PiiSanitizer.sanitize(raw));
    }

    @Test
    public void testOtpCodeIsRejected() {
        String otpMessage = "Kod podtverzhdeniya: 482910. Oplata 1500 KGS. Nikomu ne soobshchayte.";
        assertFalse(PiiSanitizer.isFinancialTransaction(otpMessage));
    }

    @Test
    public void testPromoNotificationIsRejected() {
        String promoMessage = "Keshbek do 10% v kofeynyah Bishkeka s kartoy MBank!";
        assertFalse(PiiSanitizer.isFinancialTransaction(promoMessage));
    }
}