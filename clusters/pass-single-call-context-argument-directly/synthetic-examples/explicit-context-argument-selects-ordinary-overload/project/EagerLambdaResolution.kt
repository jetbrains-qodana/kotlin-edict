package edict.examples.eagerlambda

class Candidate
class BodyResolveComponents

fun runEagerLambdaAnalysisAndFilterOutInapplicableCandidates(
    candidates: Set<Candidate>,
    components: BodyResolveComponents,
): Set<Candidate> = context(components) {
    runEagerLambdaAnalysisAndFilterOutInapplicableCandidates(candidates)
}

context(components: BodyResolveComponents)
private tailrec fun runEagerLambdaAnalysisAndFilterOutInapplicableCandidates(
    candidates: Set<Candidate>,
): Set<Candidate> {
    if (candidates.size <= 1) return candidates
    return runEagerLambdaAnalysisAndFilterOutInapplicableCandidates(candidates.drop(1).toSet())
}
