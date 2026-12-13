package io.github.kio7po.familiarsongs.test;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.item.FsItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;

/** Increment 6: crafting and cooking the ocarina (spec §3). */
public final class RecipeGameTests {
    /** A 3x3 crafting grid from three rows, where 'C' is a clay ball and anything else is empty. */
    private static CraftingInput grid(String... rows) {
        List<ItemStack> items = new ArrayList<>();
        for (String row : rows) {
            for (char c : row.toCharArray()) {
                items.add(c == 'C' ? new ItemStack(Items.CLAY_BALL) : ItemStack.EMPTY);
            }
        }
        return CraftingInput.of(3, 3, items);
    }

    private static Optional<ItemStack> craft(ServerLevel level, CraftingInput input) {
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input, level.registryAccess()));
    }

    private static void assertCrafts(GameTestHelper helper, CraftingInput input, Item expected, String what) {
        ItemStack result = craft(helper.getLevel(), input).orElse(ItemStack.EMPTY);
        helper.assertTrue(result.is(expected) && result.getCount() == 1, what + " gives " + result);
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_recipes")
    public void sevenClayBallsMakeAnUnfiredOcarina(GameTestHelper helper) {
        assertCrafts(helper, grid("C..", "CCC", "CCC"), FsItems.unfiredOcarina(), "the spec shape");
        assertCrafts(helper, grid("..C", "CCC", "CCC"), FsItems.unfiredOcarina(), "the mirrored shape");
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_recipes")
    public void otherShapesMakeNoOcarina(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (CraftingInput input : List.of(grid("...", "CCC", "CCC"), grid(".C.", "CCC", "CCC"), grid("CCC", "CCC", "C.."),
                grid("CCC", "CCC", "CCC"))) {
            Optional<ItemStack> result = craft(level, input);
            helper.assertTrue(result.isEmpty() || !result.get().is(FsItems.unfiredOcarina()),
                    "an unfired ocarina from another shape");
        }
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_recipes")
    public void onlyTheFurnaceCooksTheOcarina(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SingleRecipeInput input = new SingleRecipeInput(new ItemStack(FsItems.unfiredOcarina()));
        ItemStack result = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level)
                .map(holder -> holder.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
        helper.assertTrue(result.is(FsItems.ocarina()), "the furnace gives " + result);
        helper.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.SMOKING, input, level).isEmpty(), "smoker recipe");
        helper.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.BLASTING, input, level).isEmpty(), "blast furnace recipe");
        helper.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CAMPFIRE_COOKING, input, level).isEmpty(), "campfire recipe");
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_recipes")
    public void recipesHaveUnlockAdvancements(GameTestHelper helper) {
        for (String recipe : List.of("unfired_ocarina", "ocarina")) {
            helper.assertTrue(helper.getLevel().getServer().getAdvancements().get(FamiliarSongs.id("recipes/misc/" + recipe)) != null,
                    "unlock advancement for " + recipe);
        }
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_recipes")
    public void unfiredOcarinaDoesNotStack(GameTestHelper helper) {
        helper.assertValueEqual(new ItemStack(FsItems.unfiredOcarina()).getMaxStackSize(), 1, "stack size");
        helper.succeed();
    }
}
