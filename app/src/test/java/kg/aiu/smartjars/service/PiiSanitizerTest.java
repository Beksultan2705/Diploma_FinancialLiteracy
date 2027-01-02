package kg.aiu.smartjars.service;

import org.junit.Test;
import static org.junit.Assert.*;

public class PiiSanitizerTest {

    @Test
    public void testMbankPurchaseSanitization() {
        String raw = "Pokupka 450 KGS, Globus. Karta *4821. Ostatok: 2300.50 KGS";
        String expected = "Pokupka 450 KGS, Globus. Karta [CARD]. [BALANCE]";
        assertEquals(expected, PiiSanitizer.sanitize(raw));
    }

    @Test
    public void testBakaiP2PTransferSanitization() {
        String raw = "Perevod 1500 KGS dlya Asan A. Uspeshno. Balans: 12000 KGS";
        String expected = "Perevod 1500 KGS dlya [PERSON] Uspeshno. [BALANCE]";
        assertEquals(expected, PiiSanitizer.sanitize(raw));
    }

    @Test
    public void testOptimaTransactionSanitization() {
        String raw = "Spisanie: 120.00 KGS, Yandex Go. Dostupno: 5400 KGS";
        String expected = "Spisanie: 120.00 KGS, Yandex Go. [BALANCE]";
        assertEquals(expected, PiiSanitizer.sanitize(raw));
    }

    @Test
    public void testUppercaseCyrillicAndLatinNamesRedacted() {
        assertEquals(
                "Perevod 1500 KGS dlya [PERSON] [BALANCE]",
                PiiSanitizer.sanitize("Perevod 1500 KGS dlya ИВАНОВ И. Ostatok: 5000 KGS")
        );
        assertEquals(
                "Perevod 1500 KGS dlya [PERSON] [BALANCE]",
                PiiSanitizer.sanitize("Perevod 1500 KGS dlya IVANOV I. Ostatok: 5000 KGS")
        );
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

    @Test
    public void testMalaysianRinggitPurchaseIsAccepted() {
        assertTrue(PiiSanitizer.isFinancialTransaction("Purchase RM 18.50 at Cafe"));
        assertTrue(PiiSanitizer.isFinancialTransaction("Purchase 18.50 RM at Cafe"));
        assertFalse(PiiSanitizer.isFinancialTransaction("Please confirm 10 payment details"));
    }

    @Test
    public void testIncomingElqrRejectedWhileOutgoingAllowed() {
        assertFalse(PiiSanitizer.isFinancialTransaction("Входящий перевод ELQR 700 KGS"));
        assertFalse(PiiSanitizer.isFinancialTransaction("Поступление по ELQR 700 сом"));
        assertFalse(PiiSanitizer.isFinancialTransaction("Получен перевод 700 KGS по ELQR"));
        assertTrue(PiiSanitizer.isFinancialTransaction("Оплата ELQR 350 KGS, Globus"));
        assertTrue(PiiSanitizer.isFinancialTransaction("Перевод 1500 KGS. Получатель: Асан А."));
    }

    @Test
    public void testCurrencyAndUppercaseMerchantBeforePeriodAreKept() {
        assertEquals("Oplata 352 KGS. Globus", PiiSanitizer.sanitize("Oplata 352 KGS. Globus"));
        assertEquals("Oplata 23.50 MYR. KFC", PiiSanitizer.sanitize("Oplata 23.50 MYR. KFC."));
        assertEquals("Pokupka 450 KGS, SPAR. Karta [CARD]", PiiSanitizer.sanitize("Pokupka 450 KGS, SPAR. Karta *4821"));
    }

    @Test
    public void testInitialFormatsRedacted() {
        assertEquals("ot [PERSON]", PiiSanitizer.sanitize("ot Иванов А.А."));
        assertEquals("ot [PERSON]", PiiSanitizer.sanitize("ot ИВАНОВ А. А."));
        assertEquals("ot [PERSON]", PiiSanitizer.sanitize("ot ИвановА."));
    }

    @Test
    public void testPhoneGroupingsRedacted() {
        for (String phone : new String[]{"0555123456", "0555 123 456", "0555 12 34 56", "+996 555 123 456", "+996 (555) 12-34-56"}) {
            assertEquals("Oplata 100 KGS [PHONE]", PiiSanitizer.sanitize("Oplata 100 KGS " + phone));
        }
    }
}
