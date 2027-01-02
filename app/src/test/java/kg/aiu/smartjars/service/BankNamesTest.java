package kg.aiu.smartjars.service;

import org.junit.Test;
import static org.junit.Assert.*;

public class BankNamesTest {

    @Test
    public void testSimbankIsNotMbank() {
        assertEquals("Simbank", BankNames.fromPackage("com.doscredo.simbank"));
        assertEquals("MBank", BankNames.fromPackage("com.maanavan.mb_kyrgyzstan"));
        assertEquals("Optima24", BankNames.fromPackage("kg.optimabank.mobile"));
        assertEquals("Bank", BankNames.fromPackage("kg.elsom.wallet"));
    }

    @Test
    public void testSavedSimbankRecordsAreCorrected() {
        assertEquals("Simbank", BankNames.correct("MBank", "0|com.doscredo.simbank|7|null|10234"));
        assertEquals("MBank", BankNames.correct("MBank", "0|com.maanavan.mb_kyrgyzstan|7|null|10235"));
        assertEquals("MBank", BankNames.correct("MBank", ""));
    }
}
