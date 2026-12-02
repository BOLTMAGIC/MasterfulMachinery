package io.ticticboom.mods.mm.builder.structure.generated;

import io.ticticboom.mods.mm.Ref;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/** The machines the Structure Builder can generate to size (Mekanism's turbine, boiler and fission reactor). */
public final class GeneratedStructures {
    public static final ResourceLocation TURBINE = Ref.id("generated/mekanism_turbine");
    public static final ResourceLocation BOILER = Ref.id("generated/mekanism_boiler");
    public static final ResourceLocation FISSION = Ref.id("generated/mekanism_fission");

    private static ResourceLocation mek(String path) {
        return new ResourceLocation("mekanism", path);
    }

    private static ResourceLocation gen(String path) {
        return new ResourceLocation("mekanismgenerators", path);
    }

    public static final List<GeneratedMachine> ALL = List.of(
            new GeneratedMachine(TURBINE, new TurbineGenerator(), Map.of(
                    Role.CASING, gen("turbine_casing"), Role.GLASS, mek("structural_glass"), Role.VALVE, gen("turbine_valve"),
                    Role.VENT, gen("turbine_vent"), Role.ROTOR, gen("turbine_rotor"), Role.COMPLEX, gen("rotational_complex"),
                    Role.DISPERSER, mek("pressure_disperser"), Role.COIL, gen("electromagnetic_coil"),
                    Role.CONDENSER, gen("saturating_condenser"))),
            new GeneratedMachine(BOILER, new BoilerGenerator(), Map.of(
                    Role.CASING, mek("boiler_casing"), Role.GLASS, mek("structural_glass"), Role.VALVE, mek("boiler_valve"),
                    Role.DISPERSER, mek("pressure_disperser"), Role.HEATER, mek("superheating_element"))),
            new GeneratedMachine(FISSION, new FissionGenerator(), Map.of(
                    Role.CASING, gen("fission_reactor_casing"), Role.GLASS, mek("structural_glass"), Role.PORT, gen("fission_reactor_port"),
                    Role.LOGIC, gen("fission_reactor_logic_adapter"), Role.FUEL, gen("fission_fuel_assembly"),
                    Role.CONTROL_ROD, gen("control_rod_assembly"))));

    private GeneratedStructures() {
    }

    /** The machine with this id, when its mod is loaded; else null. */
    @Nullable
    public static GeneratedMachine get(ResourceLocation id) {
        for (GeneratedMachine machine : ALL) {
            if (machine.id().equals(id)) return machine.available() ? machine : null;
        }
        return null;
    }

    public static List<GeneratedMachine> available() {
        return ALL.stream().filter(GeneratedMachine::available).toList();
    }
}
