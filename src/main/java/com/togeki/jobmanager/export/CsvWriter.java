package com.togeki.jobmanager.export;

import java.io.ByteArrayOutputStream;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

public final class CsvWriter {

    // Limit the total uncompressed export size
    public static final long MAX_EXPORT_BYTES =
            32L * 1024 * 1024;

    private final ByteArrayOutputStream output =
            new ByteArrayOutputStream();

    private final Budget budget;


    public CsvWriter(Budget budget) {

        this.budget = budget;

        // UTF-8 BOM for spreadsheet compatibility
        write("\uFEFF");
    }


    // Share one size limit across multiple CSV documents
    public static final class Budget {

        private final long maxBytes;

        private long usedBytes;

        public Budget() {

            this(MAX_EXPORT_BYTES);
        }

        public Budget(long maxBytes) {

            if (maxBytes <= 0) {

                throw new IllegalArgumentException(
                        "Invalid export size limit.");
            }

            this.maxBytes = maxBytes;
        }

        private void consume(int size) {

            if (size > maxBytes - usedBytes) {

                throw new LimitExceededException();
            }

            usedBytes += size;
        }
    }


    public static final class LimitExceededException
            extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public LimitExceededException() {

            super("Export size limit exceeded.");
        }
    }


    // Write one CSV row
    public void row(Object... values) {

        StringBuilder line =
                new StringBuilder();

        for (int index = 0; index < values.length; index++) {

            if (index > 0) {

                line.append(',');
            }

            String value = values[index] == null
                    ? ""
                    : values[index].toString();

            value = protectFormula(value);

            // Quote every field and escape embedded quotes
            line.append('"')
                .append(value.replace("\"", "\"\""))
                .append('"');
        }

        line.append("\r\n");

        write(line.toString());
    }


    // Neutralize spreadsheet formula-like text
    private String protectFormula(String value) {

        String normalized = Normalizer.normalize(
                value,
                Normalizer.Form.NFKC);

        int offset = 0;

        while (offset < normalized.length()) {

            int cp = normalized.codePointAt(offset);

            if (Character.isISOControl(cp)
                    || Character.getType(cp)
                        == Character.FORMAT) {

                // Protect leading control characters
                return "'" + value;
            }

            if (!Character.isWhitespace(cp)
                    && !Character.isSpaceChar(cp)) {

                break;
            }

            offset += Character.charCount(cp);
        }

        if (offset < normalized.length()) {

            int first = normalized.codePointAt(offset);

            if (first == '='
                    || first == '+'
                    || first == '-'
                    || first == '@') {

                return "'" + value;
            }
        }

        return value;
    }


    private void write(String value) {

        byte[] bytes =
                value.getBytes(
                    StandardCharsets.UTF_8);

        budget.consume(bytes.length);

        output.writeBytes(bytes);
    }


    public byte[] toByteArray() {

        return output.toByteArray();
    }
}
