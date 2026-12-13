package net.pullhit;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Every melee hit a player lands pulls the target toward them instead of knocking it back.
 * This runs on the (integrated or dedicated) server, so it works in singleplayer and on servers that have the mod.
 */
public class PullHit implements ModInitializer {

    /** How hard the target is yanked toward you (vanilla knockback is about 0.4). Change and rebuild to tune. */
    private static final double PULL_STRENGTH = 0.45;

    /** Closer than this (in blocks) the target is just stopped, so it doesn't fly through you. */
    private static final double MIN_DISTANCE = 1.3;

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, baseDamageTaken, damageTaken, blocked) -> {
            if (blocked || !(source.getEntity() instanceof ServerPlayer attacker)) {
                return;
            }
            if (source.getDirectEntity() != attacker || victim == attacker) {
                return; // melee hits only, not arrows or anything else
            }

            double dx = attacker.getX() - victim.getX();
            double dz = attacker.getZ() - victim.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            double nx = dist > 1.0E-4 ? dx / dist : 0.0;
            double nz = dist > 1.0E-4 ? dz / dist : 0.0;
            double pull = dist < MIN_DISTANCE ? 0.0 : PULL_STRENGTH;

            // Replace the vanilla push with a pull; keep the vertical motion as it is.
            victim.setDeltaMovement(victim.getDeltaMovement().multiply(0.0, 1.0, 0.0).add(nx * pull, 0.0, nz * pull));
        });
    }
}
