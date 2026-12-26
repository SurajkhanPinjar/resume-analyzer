"""Evaluate saved, redacted scoring results using local Ollama models."""
import os
import sys
import json
import math

os.environ["RAGAS_DO_NOT_TRACK"] = "true"
os.environ["LANGCHAIN_TRACING_V2"] = "false"
os.environ["LANGSMITH_TRACING"] = "false"

from ragas import EvaluationDataset, evaluate
from ragas.metrics import Faithfulness, LLMContextRecall, LLMContextPrecisionWithReference
from ragas.llms import LangchainLLMWrapper
from langchain_ollama import ChatOllama

def sample(row):
    score = row["score"]
    return dict(
        user_input="Which qualifications are supported for this job? " + row["jd"],
        retrieved_contexts=[p["text"] for p in score["evidence"]],
        response=" ".join(score["strengths"]),
        reference=row["reference"],
    )

if __name__ == "__main__":
    rows = [sample(json.loads(line)) for line in open(sys.argv[1]) if line.strip()]
    if not rows or any(not r["retrieved_contexts"] or not r["response"] for r in rows):
        raise ValueError("Expected non-empty passages and generated strengths")
    judge = LangchainLLMWrapper(ChatOllama(model=os.getenv("JUDGE_MODEL", "mistral"),
                                           base_url="http://localhost:11434", temperature=0))
    result = evaluate(dataset=EvaluationDataset.from_list(rows), llm=judge,
                      metrics=[Faithfulness(), LLMContextRecall(), LLMContextPrecisionWithReference()],
                      raise_exceptions=True)
    for scores in result.scores:
        if not all(math.isfinite(v) for v in scores.values()):
            raise ValueError("Invalid judge output")
        print(json.dumps(scores))
