package ru.labhistory.app.parser;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LabValueConverterTest {
    @Test
    public void convertsSupportedAnalytesToSharedUnits() {
        assertConversion("glucose", "100", "mg/dL", "5.551", "ммоль/л");
        assertConversion("total_cholesterol", "200", "мг/дл", "5.172", "ммоль/л");
        assertConversion("creatinine", "1", "mg/dL", "88.4", "мкмоль/л");
        assertConversion("hemoglobin", "14", "g/dL", "140", "г/л");
    }

    @Test
    public void leavesUnsupportedPairsUntouched() {
        LabValueConverter.Conversion result = LabValueConverter.convert("ast", "25", "mg/dL");
        assertFalse(result.converted);
        assertEquals("25", result.value);
    }

    private void assertConversion(
            String analyte, String value, String unit, String expectedValue, String expectedUnit
    ) {
        LabValueConverter.Conversion result = LabValueConverter.convert(analyte, value, unit);
        assertTrue(result.converted);
        assertEquals(expectedValue, result.value);
        assertEquals(expectedUnit, result.unit);
    }
}
