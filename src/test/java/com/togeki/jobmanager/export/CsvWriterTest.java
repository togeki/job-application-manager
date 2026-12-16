package com.togeki.jobmanager.export;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CsvWriterTest {

    private CsvWriter createWriter() {

        return new CsvWriter(
                new CsvWriter.Budget());
    }


    private String text(CsvWriter csv) {

        return new String(
                csv.toByteArray(),
                StandardCharsets.UTF_8);
    }


    @Test
    void writesUtf8BomAndCrLf() {

        CsvWriter csv = createWriter();

        csv.row("企業名", "応募状況");
        csv.row("株式会社サンプル", "選考中");

        byte[] bytes = csv.toByteArray();

        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);

        assertEquals(
                "\uFEFF\"企業名\",\"応募状況\"\r\n"
                + "\"株式会社サンプル\",\"選考中\"\r\n",
                text(csv));
    }


    @Test
    void escapesQuotesCommasNewlinesAndNullValues() {

        CsvWriter csv = createWriter();

        csv.row(
                "A,B",
                "He said \"Hello\"",
                "一行目\n二行目",
                null,
                123);

        assertEquals(
                "\uFEFF\"A,B\","
                + "\"He said \"\"Hello\"\"\","
                + "\"一行目\n二行目\","
                + "\"\",\"123\"\r\n",
                text(csv));
    }


    @Test
    void neutralizesSpreadsheetFormulas() {

        List<String> dangerousValues = List.of(
                "=1+1",
                "+123",
                "-123",
                "@SUM(A1:A2)",
                "  =1+1",
                "\t=1+1",
                "\r=1+1",
                "\n=1+1",
                "＝1+1",
                "＠example",
                "\u200B=1+1");

        for (String value : dangerousValues) {

            CsvWriter csv = createWriter();

            csv.row(value);

            assertEquals(
                    "\uFEFF\"'" + value + "\"\r\n",
                    text(csv));
        }
    }


    @Test
    void preservesNormalText() {

        CsvWriter csv = createWriter();

        csv.row(
                "株式会社A",
                "Java + Spring Boot",
                "user@example.com",
                "https://example.com",
                "  普通の文章");

        assertEquals(
                "\uFEFF\"株式会社A\","
                + "\"Java + Spring Boot\","
                + "\"user@example.com\","
                + "\"https://example.com\","
                + "\"  普通の文章\"\r\n",
                text(csv));
    }


    @Test
    void enforcesSharedExportSizeLimit() {

        CsvWriter.Budget budget =
                new CsvWriter.Budget(12);

        CsvWriter first =
                new CsvWriter(budget);

        first.row("x");

        CsvWriter second =
                new CsvWriter(budget);

        assertThrows(
                CsvWriter.LimitExceededException.class,
                () -> second.row("y"));
    }
}
