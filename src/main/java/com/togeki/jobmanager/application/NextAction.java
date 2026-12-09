package com.togeki.jobmanager.application;

// Read-only summary of the next application activity
public record NextAction(

        String title,
        String detail,
        String kind

) {
}