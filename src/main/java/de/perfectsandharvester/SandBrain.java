package de.perfectsandharvester;

/**
 * Small, fully local adaptive decision model for sand target selection.
 *
 * It learns which target characteristics correlate with successful mining:
 * proximity, route accessibility, expected column yield, local cluster density,
 * historical region reliability, and direct visibility.
 *
 * The model only changes target ranking. It does not generate input, manipulate
 * timing, or attempt to disguise automated behavior.
 */
public final class SandBrain {
    private static final double[] DEFAULT_WEIGHTS = {
            0.18, // proximity
            0.24, // route accessibility
            0.20, // expected yield
            0.15, // cluster density
            0.13, // region reliability
            0.10  // direct visibility
    };
    private static final double LEARNING_RATE = 0.035;
    private Model model = new Model();

    public double score(Features features) {
        if (features == null) return 0.0;
        double[] values = features.toArray();
        double result = 0.0;
        for (int i = 0; i < DEFAULT_WEIGHTS.length; i++) {
            result += model.weights[i] * values[i];
        }
        return clamp(result, 0.0, 1.0);
    }

    /**
     * Online reward update. Successful targets reinforce above-average traits;
     * failed targets reduce their influence. Weights remain bounded and normalized.
     */
    public void observe(Features features, boolean success) {
        if (features == null) return;
        double[] values = features.toArray();
        double reward = success ? 1.0 : -1.0;
        double rate = LEARNING_RATE / Math.sqrt(1.0 + model.observations / 40.0);

        for (int i = 0; i < model.weights.length; i++) {
            double centeredFeature = values[i] - 0.5;
            model.weights[i] = clamp(
                    model.weights[i] + reward * rate * centeredFeature,
                    0.05, 0.45);
        }
        normalizeWeights();
        model.observations++;
        model.lastUpdatedAt = System.currentTimeMillis();
    }

    public long observations() {
        return model.observations;
    }

    public Model snapshot() {
        Model copy = new Model();
        copy.weights = model.weights.clone();
        copy.observations = model.observations;
        copy.lastUpdatedAt = model.lastUpdatedAt;
        return copy;
    }

    public void load(Model saved) {
        if (saved == null) {
            model = new Model();
            return;
        }

        Model restored = new Model();
        if (saved.weights != null && saved.weights.length == DEFAULT_WEIGHTS.length) {
            for (int i = 0; i < restored.weights.length; i++) {
                double weight = saved.weights[i];
                restored.weights[i] = Double.isFinite(weight)
                        ? clamp(weight, 0.05, 0.45) : DEFAULT_WEIGHTS[i];
            }
        }
        restored.observations = Math.max(0L, saved.observations);
        restored.lastUpdatedAt = Math.max(0L, saved.lastUpdatedAt);
        model = restored;
        normalizeWeights();
    }

    private void normalizeWeights() {
        double sum = 0.0;
        for (double weight : model.weights) sum += weight;
        if (!Double.isFinite(sum) || sum <= 0.0) {
            model.weights = DEFAULT_WEIGHTS.clone();
            return;
        }
        for (int i = 0; i < model.weights.length; i++) {
            model.weights[i] /= sum;
        }
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    public record Features(
            double proximity,
            double routeAccessibility,
            double expectedYield,
            double clusterDensity,
            double regionReliability,
            double visibility
    ) {
        public Features {
            proximity = unit(proximity);
            routeAccessibility = unit(routeAccessibility);
            expectedYield = unit(expectedYield);
            clusterDensity = unit(clusterDensity);
            regionReliability = unit(regionReliability);
            visibility = unit(visibility);
        }

        private double[] toArray() {
            return new double[]{
                    proximity, routeAccessibility, expectedYield,
                    clusterDensity, regionReliability, visibility
            };
        }

        private static double unit(double value) {
            return clamp(value, 0.0, 1.0);
        }
    }

    public static final class Model {
        public double[] weights = DEFAULT_WEIGHTS.clone();
        public long observations;
        public long lastUpdatedAt;
    }
}
