package com.dragonminez.common.init.entities;

import com.dragonminez.server.world.structure.helper.DMZStructures;
import com.dragonminez.server.world.structure.helper.StructureFrame;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.StructureStart;

public class AllMastersEntity {

    public static class MasterBeerus extends MastersEntity {
        public MasterBeerus(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "beerus";
        }
    }

    public static class MasterWhis extends MastersEntity {
        public MasterWhis(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "whis";
        }
    }

    public static class MasterPiccolo extends MastersEntity {
        public MasterPiccolo(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "piccolo";
        }
    }

    public static class MasterGohan extends MastersEntity {
        public MasterGohan(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "gohan";
        }
    }

    public static class MasterBabidi extends MastersEntity {
        public MasterBabidi(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "babidi";
        }
    }

    public static class MasterOldKai extends MastersEntity {
        public MasterOldKai(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "oldkai";
            this.setScaleVal(0.8f);
        }
    }

    public static class MasterCell extends MastersEntity {
        public MasterCell(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "cell";
            this.setScaleVal(1.1f);
        }
    }

    public static class MasterVegeta extends MastersEntity {
        public MasterVegeta(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "vegeta";
        }
    }

    public static class MasterFrieza extends MastersEntity {
        public MasterFrieza(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "frieza";
            this.setScaleVal(0.9f);
        }
    }

    public static class MasterTrunks extends MastersEntity {
        public MasterTrunks(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "trunks";
        }
    }

    public static class MasterYamcha extends MastersEntity {
        public MasterYamcha(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "yamcha";
        }
    }

    public static class MasterKrillin extends MastersEntity {
        public MasterKrillin(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "krillin";
            this.setScaleVal(0.8f);
        }
    }

    public static class MasterTien extends MastersEntity {
        public MasterTien(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "tien";
        }
    }

    public static class MasterDendeEntity extends MastersEntity {
        public MasterDendeEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "dende";
        }
    }

    public static class MasterEnmaEntity extends MastersEntity {
        public MasterEnmaEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.lookControl = new LookControl(this) {
                @Override
                public void tick() {
                }
            };
            this.masterName = "enma";
        }

        @Override
        public void tick() {
            super.tick();
            if (this.getYRot() != 180.0F) this.setYRot(180.0F);
            if (this.getYHeadRot() != 180.0F) this.setYHeadRot(180.0F);
            if (this.yBodyRot != 180.0F) this.yBodyRot = 180.0F;
            if (this.yHeadRot != 180.0F) this.yHeadRot = 180.0F;
        }
    }

    public static class MasterGeroEntity extends MastersEntity {
        public MasterGeroEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "gero";
        }
    }

    public static class MasterGokuEntity extends MastersEntity {
        public MasterGokuEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "goku";
        }
    }

    public static class MasterGuruEntity extends MastersEntity {
        // East-facing yaw, towards the entrance of the unrotated structure (0=south, 90=west, 180=north, 270=east).
        private static final float ENTRANCE_YAW = 270.0F;

        private Float facingYaw;

        public MasterGuruEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.lookControl = new LookControl(this) {
                @Override
                public void tick() {
                }
            };
            this.masterName = "guru";
        }

        @Override
        public void tick() {
            super.tick();
            if (!(this.level() instanceof ServerLevel serverLevel)) return;
            if (this.facingYaw == null) this.facingYaw = this.resolveFacingYaw(serverLevel);
            if (this.getYRot() != this.facingYaw) this.setYRot(this.facingYaw);
            if (this.getYHeadRot() != this.facingYaw) this.setYHeadRot(this.facingYaw);
            if (this.yBodyRot != this.facingYaw) this.yBodyRot = this.facingYaw;
            if (this.yHeadRot != this.facingYaw) this.yHeadRot = this.facingYaw;
        }

        private float resolveFacingYaw(ServerLevel level) {
            StructureStart start = level.structureManager().getStructureWithPieceAt(this.blockPosition(), DMZStructures.ELDER_GURU);
            return StructureFrame.core(start).map(frame -> frame.toWorldYaw(ENTRANCE_YAW)).orElse(this.getYRot());
        }
    }

    public static class MasterKaiosamaEntity extends MastersEntity {
        public MasterKaiosamaEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "kingkai";
        }
    }

    public static class MasterKarinEntity extends MastersEntity {
        public MasterKarinEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "karin";
        }
    }

    public static class MasterPopoEntity extends MastersEntity {
        public MasterPopoEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "popo";
        }
    }

    public static class MasterRoshiEntity extends MastersEntity {
        public MasterRoshiEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "roshi";
        }
    }

    public static class MasterToribotEntity extends MastersEntity {
        public MasterToribotEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "toribot";
        }
    }

    public static class MasterUranaiEntity extends MastersEntity {
        public MasterUranaiEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "baba";
        }
    }

    public static class MasterUranaiEarthEntity extends MastersEntity {
        public MasterUranaiEarthEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "baba_earth";
        }
    }

    public static class MasterGrandKaiEntity extends MastersEntity {
        public MasterGrandKaiEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "grandkai";
        }
    }

    public static class MasterOtherworldAnnouncerEntity extends MastersEntity {
        public MasterOtherworldAnnouncerEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "otherworld_announcer";
        }
    }

    public static class WorldTournamentAnnouncerEntity extends MastersEntity {
        public WorldTournamentAnnouncerEntity(EntityType<? extends PathfinderMob> pEntityType, Level pLevel) {
            super(pEntityType, pLevel);
            this.setPersistenceRequired();
            this.masterName = "world_tournament_announcer";
        }
    }




}
