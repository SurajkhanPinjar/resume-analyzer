package com.resume_analyzer.dto;

import com.resume_analyzer.dto.CandidateScore;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProcessResultResponse {
    private List<CandidateScore> results;
}