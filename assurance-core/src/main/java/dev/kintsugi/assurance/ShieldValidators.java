package dev.kintsugi.assurance;

import dev.kintsugi.assurance.CoverageAssessment.Shield;
import java.util.Map;
import java.util.UUID;

/** Allowlisted upstream shields; no target-selected plugins or automatic trust enrollment. */
public final class ShieldValidators {
    private ShieldValidators() {}

    public static ShieldBehaviorValidator requireSupported(String name) {
        if (name == null) throw new IllegalArgumentException("Unsupported behavioural shield");
        return switch (name) {
            case "java-sql-inj" -> SQL;
            case "java-base64" -> BASE64;
            default -> throw new IllegalArgumentException("Unsupported behavioural shield");
        };
    }

    private static boolean optionalTag(Map<String, String> fields, String key, String value) {
        return !fields.containsKey(key) || value.equals(fields.get(key));
    }

    private static Assessment.Behavior outcome(Map<String, String> fields, String control, String baseline) {
        if (!control.equals(fields.get("control")) || !control.equals(fields.get("after_control"))
                || !"ok".equals(fields.get("health"))) return Assessment.Behavior.INCONCLUSIVE;
        if ("guard_exception".equals(fields.get("discriminator")) && "guard_observed".equals(fields.get("behavior")))
            return Assessment.Behavior.GUARD_OBSERVED;
        if (baseline.equals(fields.get("discriminator")) && "baseline_observed".equals(fields.get("behavior")))
            return Assessment.Behavior.BASELINE_OBSERVED;
        return Assessment.Behavior.INCONCLUSIVE;
    }

    private static final ShieldBehaviorValidator SQL = new ShieldBehaviorValidator() {
        public String shieldName() { return "java-sql-inj"; }
        public boolean acceptsReady(Map<String, String> fields) {
            // Preserve the qualified SQL wire format; reject contradictory optional tags.
            return optionalTag(fields, "shield", shieldName()) && optionalTag(fields, "fixture", "sql-v1");
        }
        public String command(UUID nonce, Shield intended) {
            if (!shieldName().equals(intended.name())) throw new IllegalArgumentException("Mismatched behavioural shield");
            return "CHECK " + nonce;
        }
        public Assessment.Behavior validate(Map<String, String> ready, Map<String, String> response, Shield intended) {
            if (!shieldName().equals(intended.name()) || !acceptsReady(ready) || !acceptsReady(response))
                return Assessment.Behavior.INCONCLUSIVE;
            if (!optionalTag(ready, "digest", intended.payloadDigest())
                    || !optionalTag(response, "digest", intended.payloadDigest())) return Assessment.Behavior.INCONCLUSIVE;
            return outcome(response, "scalar", "scalar");
        }
    };

    private static final ShieldBehaviorValidator BASE64 = new ShieldBehaviorValidator() {
        public String shieldName() { return "java-base64"; }
        public boolean acceptsReady(Map<String, String> fields) {
            try {
                int feature = Integer.parseInt(fields.get("java_feature"));
                return feature >= 24 && Integer.toString(feature).equals(fields.get("java_feature"))
                        && shieldName().equals(fields.get("shield"))
                        && "base64-tail-v1".equals(fields.get("fixture"))
                        && "x86_64".equals(fields.get("architecture"))
                        && "avx_le_2".equals(fields.get("safety"));
            } catch (RuntimeException invalid) { return false; }
        }
        public String command(UUID nonce, Shield intended) {
            if (!shieldName().equals(intended.name())) throw new IllegalArgumentException("Mismatched behavioural shield");
            return "CHECK " + nonce + " " + intended.name() + " " + intended.payloadDigest();
        }
        public Assessment.Behavior validate(Map<String, String> ready, Map<String, String> response, Shield intended) {
            if (!shieldName().equals(intended.name()) || !acceptsReady(ready) || !acceptsReady(response)
                    || !ready.get("java_feature").equals(response.get("java_feature"))
                    || !intended.payloadDigest().equals(response.get("digest")))
                return Assessment.Behavior.INCONCLUSIVE;
            return outcome(response, "decoded", "jdk_rejection");
        }
    };
}
