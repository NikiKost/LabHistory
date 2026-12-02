package ru.labhistory.app.parser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Converts only explicitly supported analyte/unit pairs for consistent history charts. */
public final class LabValueConverter {
    private LabValueConverter() {
    }

    public static Conversion convert(String analyteKey, String value, String unit) {
        String number = ResultValueParser.normalizeNumber(value);
        if (number == null) {
            return new Conversion(value, UnitNormalizer.normalize(unit), false);
        }
        String normalizedUnit = UnitNormalizer.normalize(unit);
        String unitKey = normalizedUnit.toLowerCase(Locale.ROOT)
                .replace('μ', 'м').replace('µ', 'м').replace(" ", "");
        double factor;
        String targetUnit;
        switch (analyteKey == null ? "" : analyteKey) {
            case "glucose":
                if (unitKey.equals("mg/dl") || unitKey.equals("мг/дл")) {
                    factor = 0.05551; targetUnit = "ммоль/л";
                } else return unchanged(value, normalizedUnit);
                break;
            case "total_cholesterol":
            case "hdl":
            case "ldl":
                if (unitKey.equals("mg/dl") || unitKey.equals("мг/дл")) {
                    factor = 0.02586; targetUnit = "ммоль/л";
                } else return unchanged(value, normalizedUnit);
                break;
            case "triglycerides":
                if (unitKey.equals("mg/dl") || unitKey.equals("мг/дл")) {
                    factor = 0.01129; targetUnit = "ммоль/л";
                } else return unchanged(value, normalizedUnit);
                break;
            case "creatinine":
                if (unitKey.equals("mg/dl") || unitKey.equals("мг/дл")) {
                    factor = 88.4; targetUnit = "мкмоль/л";
                } else return unchanged(value, normalizedUnit);
                break;
            case "uric_acid":
                if (unitKey.equals("mg/dl") || unitKey.equals("мг/дл")) {
                    factor = 59.48; targetUnit = "мкмоль/л";
                } else return unchanged(value, normalizedUnit);
                break;
            case "total_bilirubin":
            case "direct_bilirubin":
                if (unitKey.equals("mg/dl") || unitKey.equals("мг/дл")) {
                    factor = 17.104; targetUnit = "мкмоль/л";
                } else return unchanged(value, normalizedUnit);
                break;
            case "hemoglobin":
                if (unitKey.equals("g/dl") || unitKey.equals("г/дл")) {
                    factor = 10; targetUnit = "г/л";
                } else return unchanged(value, normalizedUnit);
                break;
            default:
                return unchanged(value, normalizedUnit);
        }
        String converted = new BigDecimal(number).multiply(BigDecimal.valueOf(factor))
                .setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return new Conversion(converted, targetUnit, true);
    }

    private static Conversion unchanged(String value, String unit) {
        return new Conversion(value, unit, false);
    }

    public static final class Conversion {
        public final String value;
        public final String unit;
        public final boolean converted;

        private Conversion(String value, String unit, boolean converted) {
            this.value = value;
            this.unit = unit;
            this.converted = converted;
        }
    }
}
