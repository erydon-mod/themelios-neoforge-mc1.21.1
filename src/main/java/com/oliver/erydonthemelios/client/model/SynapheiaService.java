package com.oliver.erydonthemelios.client.model;

import com.oliver.erydonthemelios.ErydonThemelios;
import com.oliver.erydonthemelios.ThemeliosShapeFamilies;
import com.oliver.erydonthemelios.migration.ThemeliosIdMigration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

final class SynapheiaService {
    private static final AtomicLong NEXT_GENERATION = new AtomicLong();
    private static final Map<SpriteKey, List<TextureAtlasSprite>> SPRITES = new ConcurrentHashMap<>();
    private static volatile Snapshot current = Snapshot.empty();

    private SynapheiaService() {
    }

    static Snapshot publish(SynapheiaManifest.Prepared prepared) {
        long generation = NEXT_GENERATION.incrementAndGet();
        Map<ResourceLocation, LinkedHashSet<SynapheiaManifest.Rule>> mutable = new LinkedHashMap<>();
        // All aliases and sibling shapes use the original rule objects. Index
        // once per reload without hashing a rule's entire block and tile lists.
        var lookups = new IdentityHashMap<SynapheiaManifest.Rule, RuleLookup>();
        for (SynapheiaManifest.Rule rule : prepared.rules()) {
            Set<ResourceLocation> repeatOutputs = rule.method() == SynapheiaManifest.Method.REPEAT && rule.grout() == null
                    ? Set.copyOf(rule.tiles()) : Set.of();
            lookups.put(rule, new RuleLookup(new SpriteKey(generation, rule.id()), repeatOutputs));
            for (ResourceLocation block : rule.blocks()) {
                mutable.computeIfAbsent(block, ignored -> new LinkedHashSet<>()).add(rule);
                if (!ErydonThemelios.MOD_ID.equals(block.getNamespace())) {
                    continue;
                }
                ResourceLocation canonical = ResourceLocation.fromNamespaceAndPath(block.getNamespace(),
                        ThemeliosIdMigration.canonicalPath(block.getPath()));
                if (!canonical.equals(block)) {
                    mutable.computeIfAbsent(canonical, ignored -> new LinkedHashSet<>()).add(rule);
                }
                // Extend the active pack's full-block repeat rule only to its registered shape siblings.
                if (rule.method() == SynapheiaManifest.Method.REPEAT) {
                    for (String shape : ThemeliosShapeFamilies.shapesForFullBlock(canonical.getPath())) {
                        ResourceLocation sibling = ResourceLocation.fromNamespaceAndPath(ErydonThemelios.MOD_ID, shape);
                        mutable.computeIfAbsent(sibling, ignored -> new LinkedHashSet<>()).add(rule);
                    }
                }
            }
        }
        Map<ResourceLocation, List<SynapheiaManifest.Rule>> byBlock = new LinkedHashMap<>();
        mutable.forEach((block, rules) -> byBlock.put(block, List.copyOf(rules)));

        Snapshot published = new Snapshot(generation, Map.copyOf(byBlock), Collections.unmodifiableMap(lookups),
                prepared.repeatRuleCount(), prepared.overlayRuleCount(), prepared.sourcePacks());
        SPRITES.clear();
        SynapheiaRepeatBakedModel.clearCaches();
        current = published;

        SynapheiaMetrics.event("resource_reload_phase", SynapheiaMode.SYNAPHEIA, generation, fields(
                "phase", "ctm_rule_publish", "state", "end", "status", "PASS",
                "duration_ns", prepared.durationNanos(), "rule_count", prepared.rules().size(),
                "repeat_rule_count", prepared.repeatRuleCount(),
                "overlay_rule_count", prepared.overlayRuleCount(),
                "block_count", byBlock.size(), "source_packs", prepared.sourcePacks()
        ));
        ErydonThemelios.LOGGER.info("[{}] Synapheia loaded {} repeat and {} connected-overlay rules for {} blocks (generation {}).",
                ErydonThemelios.MOD_ID, prepared.repeatRuleCount(), prepared.overlayRuleCount(),
                byBlock.size(), generation);
        return published;
    }

    static Snapshot current() {
        return current;
    }

    static List<TextureAtlasSprite> sprites(Snapshot snapshot, SynapheiaManifest.Rule rule) {
        if (snapshot.generation() != current.generation() || !snapshot.active()) {
            return null;
        }
        SpriteKey key = snapshot.lookups().get(rule).spriteKey();
        List<TextureAtlasSprite> cached = SPRITES.get(key);
        if (cached != null) return cached;
        return SPRITES.computeIfAbsent(key, ignored -> {
            var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            List<TextureAtlasSprite> result = rule.tiles().stream().map(atlas).toList();
            for (int index = 0; index < result.size(); index++) {
                ResourceLocation actual = result.get(index).contents().name();
                if (!rule.tiles().get(index).equals(actual)) {
                    throw new IllegalStateException("Synapheia sprite " + rule.tiles().get(index)
                            + " is missing from the block atlas for rule " + rule.resourceId() + ".");
                }
            }
            return result;
        });
    }

    private static Map<String, Object> fields(Object... entries) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            fields.put((String) entries[index], entries[index + 1]);
        }
        return fields;
    }

    record Snapshot(long generation,
                    Map<ResourceLocation, List<SynapheiaManifest.Rule>> rulesByBlock,
                    Map<SynapheiaManifest.Rule, RuleLookup> lookups,
                    int repeatRuleCount,
                    int overlayRuleCount,
                    String sourcePacks) {
        static Snapshot empty() {
            return new Snapshot(0L, Map.of(), Map.of(), 0, 0, "<initial>");
        }

        boolean active() {
            return !rulesByBlock.isEmpty();
        }

        List<SynapheiaManifest.Rule> rulesFor(ResourceLocation blockId) {
            return rulesByBlock.getOrDefault(blockId, List.of());
        }

        String ruleId(SynapheiaManifest.Rule rule) {
            return lookups.get(rule).spriteKey().ruleId();
        }

        SynapheiaManifest.Rule groutRuleFor(ResourceLocation blockId) {
            return rulesFor(blockId).stream().filter(rule -> rule.grout() != null).findFirst().orElse(null);
        }

        SynapheiaManifest.Rule repeatRuleFor(ResourceLocation blockId,
                                               Direction face,
                                               ResourceLocation sourceSprite) {
            List<SynapheiaManifest.Rule> rules = rulesFor(blockId);
            for (SynapheiaManifest.Rule rule : rules) {
                if (sourceSprite != null && lookups.get(rule).repeatOutputs().contains(sourceSprite)) {
                    return null;
                }
            }
            for (SynapheiaManifest.Rule rule : rules) {
                if (rule.method() == SynapheiaManifest.Method.REPEAT
                        && rule.matches(face, sourceSprite)) {
                    return rule;
                }
            }
            return null;
        }

        List<SynapheiaManifest.Rule> overlayRulesFor(ResourceLocation blockId,
                                                      Direction face,
                                                      ResourceLocation sourceSprite) {
            List<SynapheiaManifest.Rule> result = null;
            for (SynapheiaManifest.Rule rule : rulesFor(blockId)) {
                if (rule.method() == SynapheiaManifest.Method.OVERLAY_CTM
                        && rule.matches(face, sourceSprite)) {
                    if (result == null) result = new ArrayList<>(1);
                    result.add(rule);
                }
            }
            return result == null ? List.of() : List.copyOf(result);
        }
    }

    private record SpriteKey(long generation, String ruleId) {
    }

    private record RuleLookup(SpriteKey spriteKey, Set<ResourceLocation> repeatOutputs) {
    }
}
