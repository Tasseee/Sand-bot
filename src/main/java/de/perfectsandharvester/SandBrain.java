package de.perfectsandharvester;

/**
 * Local adaptive decision model for mining targets, item collection, tool
 * selection and inventory urgency. It ranks ordinary gameplay choices only.
 */
public final class SandBrain {
    private static final double[] DEFAULT_MINING_WEIGHTS = {0.18, 0.24, 0.20, 0.15, 0.13, 0.10};
    private static final double[] DEFAULT_ITEM_WEIGHTS = {0.20, 0.28, 0.20, 0.16, 0.16};
    private static final double[] DEFAULT_TOOL_WEIGHTS = {0.20, 0.55, 0.25};
    private static final double[] DEFAULT_INVENTORY_WEIGHTS = {0.78, 0.22};
    private static final double LEARNING_RATE = 0.035;
    private Model model = new Model();

    public double score(Features features) {
        return scoreVector(features == null ? null : features.toArray(), model.weights);
    }

    public double scoreItem(ItemFeatures features) {
        return scoreVector(features == null ? null : features.toArray(), model.itemWeights);
    }

    public double scoreTool(ToolFeatures features) {
        return scoreVector(features == null ? null : features.toArray(), model.toolWeights);
    }

    public double scoreInventoryUrgency(InventoryFeatures features) {
        return scoreVector(features == null ? null : features.toArray(), model.inventoryWeights);
    }

    public void observe(Features features, boolean success) {
        observe(features, success ? 1.0 : -1.0);
    }

    /** Graded feedback in [-1, 1], e.g. based on mining-cycle duration. */
    public void observe(Features features, double reward) {
        if (features != null && Double.isFinite(reward)) {
            model.observations++;
            update(model.weights, features.toArray(), Math.max(-1.0, Math.min(1.0, reward)));
            stamp();
        }
    }

    public void observeItem(ItemFeatures features, boolean success) {
        if (features != null) {
            model.itemObservations++;
            update(model.itemWeights, features.toArray(), success ? 1.0 : -1.0);
            stamp();
        }
    }

    public void observeTool(ToolFeatures features, boolean success) {
        if (features != null) {
            model.toolObservations++;
            update(model.toolWeights, features.toArray(), success ? 1.0 : -1.0);
            stamp();
        }
    }

    private void update(double[] weights, double[] values, double reward) {
        long observations = model.observations + model.itemObservations + model.toolObservations;
        double rate = LEARNING_RATE / Math.sqrt(1.0 + observations / 40.0);
        for (int i = 0; i < weights.length; i++) {
            weights[i] = clamp(weights[i] + reward * rate * (values[i] - 0.5), 0.04, 0.55);
        }
        normalize(weights);
    }

    private void stamp() {
        model.lastUpdatedAt = System.currentTimeMillis();
    }

    private static double scoreVector(double[] values, double[] weights) {
        if (values == null || weights == null || values.length != weights.length) return 0.0;
        double score = 0.0;
        for (int i = 0; i < weights.length; i++) score += weights[i] * values[i];
        return clamp(score, 0.0, 1.0);
    }

    private static void normalize(double[] weights) {
        double sum = 0.0;
        for (double weight : weights) sum += weight;
        if (!Double.isFinite(sum) || sum <= 0.0) return;
        for (int i = 0; i < weights.length; i++) weights[i] /= sum;
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    public Model snapshot() {
        Model copy = new Model();
        copy.weights = model.weights.clone();
        copy.itemWeights = model.itemWeights.clone();
        copy.toolWeights = model.toolWeights.clone();
        copy.inventoryWeights = model.inventoryWeights.clone();
        copy.observations = model.observations;
        copy.itemObservations = model.itemObservations;
        copy.toolObservations = model.toolObservations;
        copy.lastUpdatedAt = model.lastUpdatedAt;
        return copy;
    }

    public void load(Model saved) {
        if (saved == null) {
            model = new Model();
            return;
        }
        Model restored = new Model();
        // Keep v6.3's mining weights and add defaults for newly introduced decision heads.
        restored.weights = validWeights(saved.weights, DEFAULT_MINING_WEIGHTS);
        restored.itemWeights = validWeights(saved.itemWeights, DEFAULT_ITEM_WEIGHTS);
        restored.toolWeights = validWeights(saved.toolWeights, DEFAULT_TOOL_WEIGHTS);
        restored.inventoryWeights = validWeights(saved.inventoryWeights, DEFAULT_INVENTORY_WEIGHTS);
        restored.observations = Math.max(0L, saved.observations);
        restored.itemObservations = Math.max(0L, saved.itemObservations);
        restored.toolObservations = Math.max(0L, saved.toolObservations);
        restored.lastUpdatedAt = Math.max(0L, saved.lastUpdatedAt);
        model = restored;
    }

    private static double[] validWeights(double[] source, double[] defaults) {
        if (source == null || source.length != defaults.length) return defaults.clone();
        double[] copy = source.clone();
        for (int i = 0; i < copy.length; i++) {
            if (!Double.isFinite(copy[i]) || copy[i] < 0.01 || copy[i] > 0.8) return defaults.clone();
        }
        normalize(copy);
        return copy;
    }

    public record Features(double proximity, double routeAccessibility, double expectedYield,
                           double clusterDensity, double regionReliability, double visibility) {
        public Features {
            proximity = unit(proximity);
            routeAccessibility = unit(routeAccessibility);
            expectedYield = unit(expectedYield);
            clusterDensity = unit(clusterDensity);
            regionReliability = unit(regionReliability);
            visibility = unit(visibility);
        }
        private double[] toArray() {
            return new double[]{proximity, routeAccessibility, expectedYield,
                    clusterDensity, regionReliability, visibility};
        }
    }

    public record ItemFeatures(double proximity, double routeAccessibility, double quantity,
                               double capacityFit, double sandPriority) {
        public ItemFeatures {
            proximity = unit(proximity);
            routeAccessibility = unit(routeAccessibility);
            quantity = unit(quantity);
            capacityFit = unit(capacityFit);
            sandPriority = unit(sandPriority);
        }
        private double[] toArray() {
            return new double[]{proximity, routeAccessibility, quantity, capacityFit, sandPriority};
        }
    }

    public record ToolFeatures(double tier, double durabilityRatio, double remainingDurability) {
        public ToolFeatures {
            tier = unit(tier);
            durabilityRatio = unit(durabilityRatio);
            remainingDurability = unit(remainingDurability);
        }
        private double[] toArray() {
            return new double[]{tier, durabilityRatio, remainingDurability};
        }
    }

    public record InventoryFeatures(double capacityPressure, double hungerPressure) {
        public InventoryFeatures {
            capacityPressure = unit(capacityPressure);
            hungerPressure = unit(hungerPressure);
        }
        private double[] toArray() {
            return new double[]{capacityPressure, hungerPressure};
        }
    }

    private static double unit(double value) {
        return clamp(value, 0.0, 1.0);
    }

    public static final class Model {
        // "weights" remains the v6.3 mining model field for save compatibility.
        public double[] weights = DEFAULT_MINING_WEIGHTS.clone();
        public double[] itemWeights = DEFAULT_ITEM_WEIGHTS.clone();
        public double[] toolWeights = DEFAULT_TOOL_WEIGHTS.clone();
        public double[] inventoryWeights = DEFAULT_INVENTORY_WEIGHTS.clone();
        public long observations;
        public long itemObservations;
        public long toolObservations;
        public long lastUpdatedAt;
    }
}
