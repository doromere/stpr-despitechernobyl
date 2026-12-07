package ru.despitechernobyl.mc.sound;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;

/**
 * Звуковые события мода. Сами файлы звуков описаны в assets/despitechernobyl/sounds.json,
 * который собирает tools/prepare_sound.py из ваших файлов (см. docs/16-sound-guide.md).
 * Чтобы добавить звук: добавьте имя в tools/sound_events.py и сюда.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ModSounds {

    public static final SoundEvent RADIATION_LEVEL_1 = create("radiation_level_1");
    public static final SoundEvent RADIATION_LEVEL_2 = create("radiation_level_2");
    public static final SoundEvent RADIATION_LEVEL_3_DEATH = create("radiation_level_3_death");
    public static final SoundEvent BIO_LEVEL_1 = create("bio_level_1");
    public static final SoundEvent BIO_LEVEL_2 = create("bio_level_2");
    public static final SoundEvent BIO_LEVEL_3_DEATH = create("bio_level_3_death");
    public static final SoundEvent PSI_LEVEL_1 = create("psi_level_1");
    public static final SoundEvent PSI_LEVEL_2 = create("psi_level_2");
    public static final SoundEvent PSI_LEVEL_3_DEATH = create("psi_level_3_death");
    public static final SoundEvent RADIATION_PULSE = create("radiation_pulse");
    public static final SoundEvent RAD_LEVEL_UP = create("rad_level_up");
    public static final SoundEvent RAD_ZONE_ENTER = create("rad_zone_enter");
    public static final SoundEvent UI_OPEN = create("ui_open");
    public static final SoundEvent UI_CLOSE = create("ui_close");
    public static final SoundEvent ITEM_PICKUP = create("item_pickup");
    public static final SoundEvent ITEM_MOVE = create("item_move");
    public static final SoundEvent ITEM_EQUIP = create("item_equip");
    public static final SoundEvent ITEM_UNEQUIP = create("item_unequip");
    public static final SoundEvent ITEM_DROP = create("item_drop");
    public static final SoundEvent WORKBENCH_OPEN = create("workbench_open");
    public static final SoundEvent WORKBENCH_CRAFT_START = create("workbench_craft_start");
    public static final SoundEvent WORKBENCH_CRAFT_DONE = create("workbench_craft_done");
    public static final SoundEvent WORKBENCH_LEARN = create("workbench_learn");
    public static final SoundEvent WORKBENCH_REPAIR = create("workbench_repair");
    public static final SoundEvent WORKBENCH_UPGRADE = create("workbench_upgrade");
    public static final SoundEvent WORKBENCH_UPGRADE_FAIL = create("workbench_upgrade_fail");
    public static final SoundEvent ANOMALY_SPRINGBOARD_AMBIENT = create("anomaly_springboard_ambient");
    public static final SoundEvent ANOMALY_SPRINGBOARD_LAUNCH = create("anomaly_springboard_launch");
    public static final SoundEvent ANOMALY_SPRINGBOARD_WHOOSH = create("anomaly_springboard_whoosh");
    public static final SoundEvent ANOMALY_VORTEX_IDLE = create("anomaly_vortex_idle");
    public static final SoundEvent ANOMALY_VORTEX_CHARGE = create("anomaly_vortex_charge");
    public static final SoundEvent ANOMALY_VORTEX_DISCHARGE = create("anomaly_vortex_discharge");
    public static final SoundEvent ANOMALY_FRY_AMBIENT = create("anomaly_fry_ambient");
    public static final SoundEvent ANOMALY_FRY_BURN = create("anomaly_fry_burn");
    public static final SoundEvent ANOMALY_BUBBLE_IDLE = create("anomaly_bubble_idle");
    public static final SoundEvent ANOMALY_BUBBLE_DEPART = create("anomaly_bubble_depart");
    public static final SoundEvent ANOMALY_BUBBLE_ARRIVE = create("anomaly_bubble_arrive");
    public static final SoundEvent ANOMALY_KISSEL_IDLE = create("anomaly_kissel_idle");
    public static final SoundEvent ANOMALY_KISSEL_HIT = create("anomaly_kissel_hit");
    public static final SoundEvent ANOMALY_FUZZ_TOUCH = create("anomaly_fuzz_touch");
    public static final SoundEvent ANOMALY_PENDULUM_WAVE = create("anomaly_pendulum_wave");
    public static final SoundEvent ANOMALY_PLASMA_IDLE = create("anomaly_plasma_idle");
    public static final SoundEvent ANOMALY_PLASMA_ZAP = create("anomaly_plasma_zap");
    public static final SoundEvent ANOMALY_WHIRL_IDLE = create("anomaly_whirl_idle");
    public static final SoundEvent ANOMALY_WHIRL_ACTION = create("anomaly_whirl_action");
    public static final SoundEvent ANOMALY_ELECTRA_IDLE = create("anomaly_electra_idle");
    public static final SoundEvent ANOMALY_ELECTRA_CHARGE = create("anomaly_electra_charge");
    public static final SoundEvent ANOMALY_ELECTRA_DISCHARGE = create("anomaly_electra_discharge");
    public static final SoundEvent EMISSION_SIREN = create("emission_siren");
    public static final SoundEvent EMISSION_INTRO = create("emission_intro");
    public static final SoundEvent EMISSION_WAVE = create("emission_wave");
    public static final SoundEvent EMISSION_HIT = create("emission_hit");
    public static final SoundEvent EMISSION_END = create("emission_end");
    public static final SoundEvent EMISSION_THUNDER = create("emission_thunder");
    public static final SoundEvent PDA_DRAW = create("pda_draw");
    public static final SoundEvent PDA_HOLSTER = create("pda_holster");
    public static final SoundEvent PDA_ZOOM_IN = create("pda_zoom_in");
    public static final SoundEvent PDA_ZOOM_OUT = create("pda_zoom_out");
    public static final SoundEvent PDA_TAB = create("pda_tab");
    public static final SoundEvent PDA_CLICK = create("pda_click");

    private static final SoundEvent[] ALL = {
            RADIATION_LEVEL_1, RADIATION_LEVEL_2, RADIATION_LEVEL_3_DEATH, BIO_LEVEL_1, BIO_LEVEL_2, BIO_LEVEL_3_DEATH, PSI_LEVEL_1, PSI_LEVEL_2, PSI_LEVEL_3_DEATH, RADIATION_PULSE, RAD_LEVEL_UP, RAD_ZONE_ENTER, UI_OPEN, UI_CLOSE, ITEM_PICKUP, ITEM_MOVE, ITEM_EQUIP, ITEM_UNEQUIP, ITEM_DROP,
            WORKBENCH_OPEN, WORKBENCH_CRAFT_START, WORKBENCH_CRAFT_DONE, WORKBENCH_LEARN, WORKBENCH_REPAIR, WORKBENCH_UPGRADE, WORKBENCH_UPGRADE_FAIL,
            ANOMALY_SPRINGBOARD_AMBIENT, ANOMALY_SPRINGBOARD_LAUNCH, ANOMALY_SPRINGBOARD_WHOOSH, ANOMALY_VORTEX_IDLE, ANOMALY_VORTEX_CHARGE, ANOMALY_VORTEX_DISCHARGE,
            ANOMALY_ELECTRA_IDLE, ANOMALY_ELECTRA_CHARGE, ANOMALY_ELECTRA_DISCHARGE,
            ANOMALY_WHIRL_IDLE, ANOMALY_WHIRL_ACTION, ANOMALY_FRY_AMBIENT, ANOMALY_FRY_BURN,
            ANOMALY_PLASMA_IDLE, ANOMALY_PLASMA_ZAP, ANOMALY_PENDULUM_WAVE,
            ANOMALY_KISSEL_IDLE, ANOMALY_KISSEL_HIT, ANOMALY_FUZZ_TOUCH,
            ANOMALY_BUBBLE_IDLE, ANOMALY_BUBBLE_DEPART, ANOMALY_BUBBLE_ARRIVE,
            EMISSION_SIREN, EMISSION_INTRO, EMISSION_WAVE, EMISSION_HIT, EMISSION_END, EMISSION_THUNDER,
            PDA_DRAW, PDA_HOLSTER, PDA_ZOOM_IN, PDA_ZOOM_OUT, PDA_TAB, PDA_CLICK
    };

    private ModSounds() {
    }

    private static SoundEvent create(String name) {
        ResourceLocation id = new ResourceLocation(Reference.MOD_ID, name);
        return new SoundEvent(id).setRegistryName(id);
    }

    @SubscribeEvent
    public static void registerSounds(RegistryEvent.Register<SoundEvent> event) {
        event.getRegistry().registerAll(ALL);
    }
}
