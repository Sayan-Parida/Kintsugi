package dev.kintsugi.assurance;

import dev.kintsugi.assurance.CoverageAssessment.Shield;
import java.util.Map;
import java.util.UUID;

/** Fixed fixture semantics only. Identity, time, nonce and verified host binding belong to the session. */
public interface ShieldBehaviorValidator {
    String shieldName();
    boolean acceptsReady(Map<String, String> ready);
    String command(UUID nonce, Shield intended);
    Assessment.Behavior validate(Map<String, String> ready, Map<String, String> response, Shield intended);
}
