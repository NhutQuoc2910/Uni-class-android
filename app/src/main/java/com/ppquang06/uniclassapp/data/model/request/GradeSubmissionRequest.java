package com.ppquang06.uniclassapp.data.model.request;

import com.google.gson.annotations.SerializedName;

public class GradeSubmissionRequest {
    @SerializedName("score")
    private Double score;

    @SerializedName("feedback")
    private String feedback;

    @SerializedName("publishAll")
    private Boolean publishAll;

    @SerializedName("action")
    private String action;

    @SerializedName("submissionVersion") private String submissionVersion;
    @SerializedName("draftVersion") private String draftVersion;
    @SerializedName("draftBatchVersion") private String draftBatchVersion;

    public GradeSubmissionRequest() {}

    public GradeSubmissionRequest withReviewVersions(String submissionVersion, String draftVersion, String draftBatchVersion) {
        this.submissionVersion = submissionVersion;
        this.draftVersion = draftVersion;
        this.draftBatchVersion = draftBatchVersion;
        return this;
    }

    public GradeSubmissionRequest(Double score, String feedback, Boolean publishAll, String action) {
        this(score, feedback, publishAll);
        this.action = action;
    }

    public GradeSubmissionRequest(Double score, String feedback, Boolean publishAll) {
        this.score = score;
        this.feedback = feedback;
        this.publishAll = publishAll;
    }

    public String getAction() {
        return action;
    }

    public Double getScore() {
        return score;
    }

    public void setScore(Double score) {
        this.score = score;
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }

    public Boolean getPublishAll() {
        return publishAll;
    }

    public void setPublishAll(Boolean publishAll) {
        this.publishAll = publishAll;
    }
}
