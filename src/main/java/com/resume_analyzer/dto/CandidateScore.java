package com.resume_analyzer.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CandidateScore {

    private String candidateId;
    private String name;
    private String email;
    private String phone;

    private Integer overallScore;
    private Double confidence;

    private List<String> strengths;
    private List<String> gaps;
    private String recommendation;
    private String retrievalMode;
    private List<com.resume_analyzer.service.ResumeRetrieval.Passage> evidence;
}