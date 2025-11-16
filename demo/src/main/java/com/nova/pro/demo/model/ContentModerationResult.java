package com.nova.pro.demo.model;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Builder
@Getter
public class ContentModerationResult {
    private  boolean containsHatefulContent;
    private  double confidenceScore;
    private  List<String> detectedCategories;
    private  String description;
    private  String severity;
    private  String recommendations;
    private  String rawResponse;

//    private ContentModerationResult(Builder builder) {
//        this.containsHatefulContent = builder.containsHatefulContent;
//        this.confidenceScore = builder.confidenceScore;
//        this.detectedCategories = builder.detectedCategories;
//        this.description = builder.description;
//        this.severity = builder.severity;
//        this.recommendations = builder.recommendations;
//        this.rawResponse = builder.rawResponse;
//    }

//
//    // Getters
//    public boolean containsHatefulContent() { return containsHatefulContent; }
//    public double getConfidenceScore() { return confidenceScore; }
//    public List<String> getDetectedCategories() { return detectedCategories; }
//    public String getDescription() { return description; }
//    public String getSeverity() { return severity; }
//    public String getRecommendations() { return recommendations; }
//    public String getRawResponse() { return rawResponse; }

    @Override
    public String toString() {
        return String.format(
                "ContentModerationResult{containsHatefulContent=%s, confidenceScore=%.2f");
    }
}