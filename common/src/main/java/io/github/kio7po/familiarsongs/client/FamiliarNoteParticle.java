package io.github.kio7po.familiarsongs.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * The familiar note particle: vanilla's note texture and colours, with the movement and lifetime of vanilla's
 * heart particle (the taming hearts), so that it rises slowly and lasts long enough to be seen.
 */
public class FamiliarNoteParticle extends TextureSheetParticle {
    protected FamiliarNoteParticle(ClientLevel level, double x, double y, double z, double colour) {
        super(level, x, y, z, 0.0, 0.0, 0.0);
        // Same values as vanilla's HeartParticle.
        this.speedUpWhenYMotionIsBlocked = true;
        this.friction = 0.86F;
        this.xd *= 0.01F;
        this.yd *= 0.01F;
        this.zd *= 0.01F;
        this.yd += 0.1;
        this.quadSize *= 1.5F;
        this.lifetime = 16;
        this.hasPhysics = false;
        // Same colours as vanilla's NoteParticle.
        this.rCol = Math.max(0.0F, Mth.sin(((float) colour + 0.0F) * Mth.TWO_PI) * 0.65F + 0.35F);
        this.gCol = Math.max(0.0F, Mth.sin(((float) colour + 0.33333334F) * Mth.TWO_PI) * 0.65F + 0.35F);
        this.bCol = Math.max(0.0F, Mth.sin(((float) colour + 0.6666667F) * Mth.TWO_PI) * 0.65F + 0.35F);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    public float getQuadSize(float partialTick) {
        return this.quadSize * Mth.clamp((this.age + partialTick) / this.lifetime * 32.0F, 0.0F, 1.0F);
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                      double xSpeed, double ySpeed, double zSpeed) {
            FamiliarNoteParticle particle = new FamiliarNoteParticle(level, x, y, z, xSpeed);
            particle.pickSprite(sprites);
            return particle;
        }
    }
}
