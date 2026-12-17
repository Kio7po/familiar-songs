package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.particle.FsParticles;
import io.github.kio7po.familiarsongs.summon.SummonEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * Particles shown on a linked creature, seen by every player nearby: a puff of smoke where a summoned creature
 * leaves and where it arrives, and rising notes in its melody's colours when it is linked.
 */
final class FamiliarEffects {
    private static final int PUFF_COUNT = 20;
    private static final double PUFF_SPEED = 0.02;
    /** The notes appear this high above a random point of the creature, as vanilla's taming hearts do. */
    private static final double NOTES_RAISE = 0.5;

    /** The summon effects: a puff where the creature leaves and where it arrives. */
    static final SummonEffects SUMMON = new SummonEffects() {
        @Override
        public void departed(ServerLevel level, AABB box) {
            puff(level, box);
        }

        @Override
        public void arrived(Entity entity) {
            puff((ServerLevel) entity.level(), entity.getBoundingBox());
        }
    };

    private FamiliarEffects() {
    }

    /**
     * Shown when the creature has just been linked to {@code melody}: one familiar note per note of the melody, in
     * its colour, placed like vanilla's taming hearts (a random point of the creature's box, raised).
     */
    static void linked(Entity entity, Melody melody) {
        ServerLevel level = (ServerLevel) entity.level();
        for (var note : melody.notes()) {
            double x = entity.getRandomX(1.0);
            double y = entity.getRandomY() + NOTES_RAISE;
            double z = entity.getRandomZ(1.0);
            // With a count of 0, the x offset reaches the particle as its colour: a note block's note / 24.
            level.sendParticles(FsParticles.familiarNote(), x, y, z, 0, MinigameUtils.noteBlockNote(note) / 24.0, 0, 0, 1);
        }
    }

    /** Smoke over the whole box, like the one vanilla shows when a mob dies. */
    private static void puff(ServerLevel level, AABB box) {
        level.sendParticles(ParticleTypes.POOF, box.getCenter().x, box.getCenter().y, box.getCenter().z, PUFF_COUNT,
                box.getXsize() / 2, box.getYsize() / 2, box.getZsize() / 2, PUFF_SPEED);
    }
}
