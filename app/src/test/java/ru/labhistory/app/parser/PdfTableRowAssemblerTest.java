package ru.labhistory.app.parser;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import ru.labhistory.app.domain.ReviewResultInput;

public class PdfTableRowAssemblerTest {
    private static final float PAGE_WIDTH = 600f;
    private static final float PAGE_HEIGHT = 840f;

    @Test
    public void assemble_keepsTableColumnsAndJoinsWrappedNames() {
        List<PdfTableRowAssembler.Glyph> glyphs = new ArrayList<>();
        glyphs.add(glyph(1, 35, 60, "Показатель", true));
        glyphs.add(glyph(1, 195, 60, "Значение", true));
        glyphs.add(glyph(1, 35, 80, "Клинический анализ", true));

        glyphs.add(glyph(1, 35, 100, "Тест первый, количество", false));
        glyphs.add(glyph(1, 195, 100, "174", false));
        glyphs.add(glyph(1, 250, 100, "Повышенный", false));
        glyphs.add(glyph(1, 300, 100, "г/л", false));
        glyphs.add(glyph(1, 350, 100, "130-160", false));
        glyphs.add(glyph(1, 35, 114, "в крови", false));

        glyphs.add(glyph(2, 35, 40, "Тест второй", false));
        glyphs.add(glyph(2, 195, 40, "2.85", false));
        glyphs.add(glyph(2, 300, 40, "10^9/л", false));
        glyphs.add(glyph(2, 350, 40, "0.8-3.6", false));
        glyphs.add(glyph(2, 35, 80, "Заключение", false));

        List<ReviewResultInput> results = new PdfTableRowAssembler().assemble(glyphs);

        assertEquals(2, results.size());
        assertEquals("Тест первый, количество в крови", results.get(0).testName);
        assertEquals("174", results.get(0).value);
        assertEquals("г/л", results.get(0).unit);
        assertEquals("130-160", results.get(0).referenceText);
        assertEquals("Тест второй", results.get(1).testName);
        assertEquals("2.85", results.get(1).value);
    }

    @Test
    public void assemble_keepsMissingValueSeparateFromPreviousResult() {
        List<PdfTableRowAssembler.Glyph> glyphs = List.of(
                glyph(1, 35, 60, "Показатель", true),
                glyph(1, 35, 100, "Гемоглобин", false),
                glyph(1, 195, 100, "150", false),
                glyph(1, 35, 120, "Глюкоза", false),
                glyph(1, 300, 120, "ммоль/л", false),
                glyph(1, 350, 120, "4-6", false)
        );

        List<ReviewResultInput> results = new PdfTableRowAssembler().assemble(glyphs);

        assertEquals(2, results.size());
        assertEquals("Гемоглобин", results.get(0).testName);
        assertEquals("150", results.get(0).value);
        assertEquals("Глюкоза", results.get(1).testName);
        assertEquals("", results.get(1).value);
        assertEquals("ммоль/л", results.get(1).unit);
    }

    @Test
    public void assembleInvitroKeepsReferenceSeparateFromComments() {
        List<ReviewResultInput> rows = new PdfTableRowAssembler().assemble(List.of(
                glyph(1, 22, 60, "Исследование", false),
                glyph(1, 155, 60, "Результат", false),
                glyph(1, 20, 100, "АлАТ", false),
                glyph(1, 154, 100, "14", true),
                glyph(1, 239, 100, "Ед/л", false),
                glyph(1, 308, 100, "< 31", false),
                glyph(1, 400, 100, "Комментарий 5-10", false),
                glyph(1, 400, 115, "1 триместр: 1-3", false),
                glyph(1, 20, 130, "Исполнитель врач", false)
        ), true);

        assertEquals(1, rows.size());
        assertEquals("АлАТ", rows.get(0).testName);
        assertEquals("14", rows.get(0).value);
        assertEquals("Ед/л", rows.get(0).unit);
        assertEquals("< 31", rows.get(0).referenceText);
    }

    @Test
    public void assembleLab4uSeparatesArrowsAndKeepsResultsWithDifferentUnits() {
        List<ReviewResultInput> rows = new PdfTableRowAssembler().assembleLab4u(List.of(
                glyph(1, 87, 55, "Наименование теста", true),
                glyph(1, 398, 55, "Единицы", true),
                glyph(1, 489, 55, "Референсные", true),
                glyph(1, 46, 84, "Показатель А", false),
                glyph(1, 330, 84, "↑", true),
                glyph(1, 342, 84, "11.250", true),
                glyph(1, 397, 84, "мкг/л", false),
                glyph(1, 493, 84, "<12", false),
                glyph(1, 46, 102, "Показатель А", false),
                glyph(1, 330, 102, "↓", true),
                glyph(1, 342, 102, "8.5", true),
                glyph(1, 397, 102, "%", false),
                glyph(1, 493, 102, "10-20", false),
                glyph(2, 46, 40, "Строка перед заголовком", false),
                glyph(2, 342, 40, "99", true)
        ));

        assertEquals(2, rows.size());
        assertEquals("Показатель А", rows.get(0).testName);
        assertEquals("11.250", rows.get(0).value);
        assertEquals("мкг/л", rows.get(0).unit);
        assertEquals("<12", rows.get(0).referenceText);
        assertEquals("8.5", rows.get(1).value);
        assertEquals("%", rows.get(1).unit);
        assertEquals("10-20", rows.get(1).referenceText);
    }

    private PdfTableRowAssembler.Glyph glyph(
            int page,
            float x,
            float y,
            String text,
            boolean bold
    ) {
        return new PdfTableRowAssembler.Glyph(
                page,
                PAGE_WIDTH,
                PAGE_HEIGHT,
                x,
                y,
                Math.max(5f, text.length() * 5f),
                10f,
                text,
                bold
        );
    }
}
