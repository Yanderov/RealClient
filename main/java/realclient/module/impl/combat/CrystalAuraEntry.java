package realclient.module.impl.combat;

import net.minecraft.entity.decoration.EndCrystalEntity;

public record CrystalAuraEntry(EndCrystalEntity crystal, float enemyDamage, float selfDamage) {
}
