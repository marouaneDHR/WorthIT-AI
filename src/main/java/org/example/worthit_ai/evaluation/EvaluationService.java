package org.example.worthit_ai.evaluation;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class EvaluationService {

    private final BigDecimal high = new BigDecimal("4579.00");
    private final BigDecimal low = new BigDecimal("3978.00");

    public EvaluationResponse mockEvaluation(EvaluationRequest req){
        EvaluationResults verdict;
        BigDecimal price = req.askingPrice();

        if (price.compareTo(high) > 0) {
            verdict = EvaluationResults.ABOVE_RANGE;
        } else if (price.compareTo(low) < 0) {
            verdict = EvaluationResults.BELOW_RANGE;
        } else {
            verdict = EvaluationResults.WITHIN_RANGE;
        }

        return new EvaluationResponse(true,"USD",
                low,
                high,
                verdict);
    }
}
