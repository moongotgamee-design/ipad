package net.pullhit;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Every melee hit a player lands yanks the target toward them instead of knocking it back.
 * Runs on the server (integrated or dedicated), so it works in singleplayer and on any server that has this mod.
 */
public class PullHit implements ModInitializer {

    /** Pull speed per block of distance. Higher = a harder yank. */
    private static final double PULL_PER_BLOCK = 0.55;

    /** Upper limit on the pull speed (vanilla knockback is about 0.4). */
    private static final double MAX_PULL = 1.6;

    /** Targets stop about this far in front of you, so they don't fly through you. */
    private static final double STOP_DISTANCE = 1.0;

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

            // Farther targets get yanked harder, so they land right in front of you.
            double pull = Math.min(MAX_PULL, Math.max(0.0, dist - STOP_DISTANCE) * PULL_PER_BLOCK);

            // Replace the vanilla push with the pull; keep the vertical motion as it is.
            victim.setDeltaMovement(victim.getDeltaMovement().multiply(0.0, 1.0, 0.0).add(nx * pull, 0.0, nz * pull));
        });
    }
}
