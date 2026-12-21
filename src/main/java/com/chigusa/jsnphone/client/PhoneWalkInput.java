package com.chigusa.jsnphone.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;

import java.util.function.BooleanSupplier;

/**
 * 歩きスマホ用の操作。
 * NeoForge では、画面（スマホ）を開いている間は移動キーが「押されていない」あつかいになるので、
 * スマホを開いている間だけ、キーボードを直接見て歩かせる。
 */
public class PhoneWalkInput extends Input {
    private final BooleanSupplier paused;   // 文字を打っているときは止める

    public PhoneWalkInput(BooleanSupplier paused) {
        this.paused = paused;
    }

    private static boolean held(KeyMapping k) {
        InputConstants.Key key = k.getKey();
        if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() < 0) return false;
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key.getValue());
    }

    @Override
    public void tick(boolean slow, float slowFactor) {
        var o = Minecraft.getInstance().options;
        boolean stop = paused.getAsBoolean();
        up = !stop && held(o.keyUp);
        down = !stop && held(o.keyDown);
        left = !stop && held(o.keyLeft);
        right = !stop && held(o.keyRight);
        jumping = !stop && held(o.keyJump);
        shiftKeyDown = !stop && held(o.keyShift);
        forwardImpulse = up == down ? 0 : up ? 1 : -1;
        leftImpulse = left == right ? 0 : left ? 1 : -1;
        if (slow) {
            leftImpulse *= slowFactor;
            forwardImpulse *= slowFactor;
        }
        // ダッシュ（ふだんはダッシュキーの判定も画面で止まるので、ここで）
        var p = Minecraft.getInstance().player;
        if (p != null && !stop && up && held(o.keySprint) && !p.isSprinting() && p.getFoodData().getFoodLevel() > 6) p.setSprinting(true);
    }
}
