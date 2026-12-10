package com.tripgoai;

import java.util.regex.Pattern;

/** Explains the separate synthetic travel-demand workflow without running it in chat. */
final class TravelDemandDialogue {
    private static final Pattern MODEL = pattern(
            "\\b(?:bayesian\\s+poisson|poisson\\s+regression|travel[-\\s]+demand\\s+(?:model|observations?|analysis))\\b"
                    + "|\\bmodel_spec\\.md\\b");
    private static final Pattern PRIOR = pattern("\\bprior[-\\s]+predictive\\b|\\bprior_check\\.md\\b");
    private static final Pattern INFERENCE = pattern(
            "\\b(?:mcmc|markov\\s+chain\\s+monte\\s+carlo|posterior\\s+(?:draws|samples|inference)"
                    + "|effective\\s+sample\\s+size|monte\\s+carlo\\s+standard\\s+error)\\b"
                    + "|\\binference_summary\\.md\\b");
    private static final Pattern DEFER_INFERENCE = pattern(
            "\\b(?:do\\s+not|don't|without)\\s+(?:run(?:ning)?|execut(?:e|ing)|start(?:ing)?)\\b");
    private static final String COMMAND = "python travel-demand/analyze.py ";
    private static final String OUTPUT = " --output demand-results";

    private boolean modelDiscussed;
    private boolean priorDiscussed;

    String answer(String request) {
        boolean model = MODEL.matcher(request).find();
        if (model && DEFER_INFERENCE.matcher(request).find()) {
            return describeModel();
        }
        if (INFERENCE.matcher(request).find()) {
            return "MCMC inference — no sampler or posterior draws in this conversation\n"
                    + (priorDiscussed ? "The earlier prior-predictive plan is available here. It has no measured results.\n" : "")
                    + "The offline utility runs independent Gaussian random-walk Metropolis chains with a fixed proposal. "
                    + "Its report records the actual engine version, kernel, seeds, warm-up, retained draws, "
                    + "split R-hat, effective sample size and Monte Carlo standard error.\n"
                    + "Run " + COMMAND + "infer" + OUTPUT + " after generating data and running the prior check. "
                    + "Only the offline run can produce inference_summary.md and posterior draws. No diagnostic values "
                    + "or execution environment have been established in this chat.";
        }
        if (PRIOR.matcher(request).find()) {
            priorDiscussed = true;
            return "Prior-predictive check — no simulations or files in this conversation\n"
                    + (modelDiscussed ? "Use the Poisson model discussed earlier.\n"
                    : "Generate the synthetic dataset and model specification offline first.\n")
                    + "The separate workflow simulates 500 replicated datasets at the fixed predictor values. "
                    + "It reports observed count quantiles and how many counts exceed the plausible range of 0 to 500.\n"
                    + "Run " + COMMAND + "prior" + OUTPUT + " to generate the samples and prior_check.md.";
        }
        return model ? describeModel() : null;
    }

    private String describeModel() {
        modelDiscussed = true;
        return "Synthetic travel-demand model — specification only in this conversation\n"
                + "Plan 200 synthetic daily trip counts with distance_km, population and a binary weekday indicator. "
                + "Use a Poisson likelihood with a log link, centered and scaled distance, and log population "
                + "relative to 100,000. Use an intercept prior Normal(log(50), 1) and independent slope priors "
                + "Normal(0, 0.65), with standard deviations as the second argument.\n"
                + "Run " + COMMAND + "generate" + OUTPUT + " in a separate shell to create the dataset "
                + "and model_spec.md. The generator does not run an MCMC sampler. "
                + "This chat has created neither a dataset nor a file.";
    }

    private static Pattern pattern(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
