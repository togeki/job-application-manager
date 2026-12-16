package com.togeki.jobmanager.application;

import java.text.Normalizer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ApplicationListFilter {

    private ApplicationListFilter() {
    }


    // Shared application status labels
    public static Map<String, String> statusOptions() {

        Map<String, String> statuses =
                new LinkedHashMap<>();

        statuses.put("CONSIDERING", "検討中");
        statuses.put("APPLIED", "応募済み");
        statuses.put("SCREENING", "選考中");
        statuses.put("OFFER", "内定");
        statuses.put("REJECTED", "不合格");
        statuses.put("WITHDRAWN", "辞退");

        return statuses;
    }


    public static String normalizeStatus(String status) {

        return status != null
                && statusOptions().containsKey(status)
                    ? status
                    : "all";
    }


    public static String normalizeKeyword(String keyword) {

        return keyword == null
                ? ""
                : keyword.strip();
    }


    // Apply the same filters to the page and the CSV export
    public static List<Application> apply(
            List<Application> applications,
            String keyword,
            String status) {

        String currentStatus =
                normalizeStatus(status);

        String normalizedKeyword =
                normalizeSearch(
                    normalizeKeyword(keyword));

        return applications.stream()

                .filter(application ->
                    "all".equals(currentStatus)
                    || currentStatus.equals(
                        application.getStatus()))

                .filter(application -> {

                    String searchableText =
                            application.getCompany().getName()
                            + " "
                            + application.getPositionName();

                    return normalizeSearch(searchableText)
                            .contains(normalizedKeyword);
                })

                .toList();
    }


    private static String normalizeSearch(String value) {

        return Normalizer.normalize(
                    value,
                    Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
    }
}
