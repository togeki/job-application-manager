
package com.togeki.jobmanager.company;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CompanyForm {

    @NotBlank(message = "企業名を入力してください。")
    @Size(max = 200, message = "企業名は200文字以内で入力してください。")
    private String name;

    @Size(max = 100, message = "業種は100文字以内で入力してください。")
    private String industry;

    @Size(max = 2048, message = "URLが長すぎます。")
    private String websiteUrl;

    public CompanyForm() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getIndustry() {
        return industry;
    }

    public void setIndustry(String industry) {
        this.industry = industry;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public void setWebsiteUrl(String websiteUrl) {
        this.websiteUrl = websiteUrl;
    }
}
