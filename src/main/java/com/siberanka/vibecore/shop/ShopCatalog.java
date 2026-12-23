package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.DefinitionFiles;
import com.siberanka.vibecore.project.Identifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Every shop file of {@code shops/}, validated and compiled into menu
 * documents. {@code shops/hub.yml} is reserved for the hub's own settings.
 *
 * @param shops     valid shops by id
 * @param documents generated menu documents by menu id, in a stable order
 * @param owners    the shop whose file produced each generated menu
 * @param hub       id of the generated hub menu, or null when no shop declares a category
 */
public record ShopCatalog(Map<Identifier, ShopDefinition> shops, Map<Identifier, Map<String, Object>> documents,
                          Map<Identifier, Identifier> owners, Identifier hub) {

    public static final String FOLDER = "shops";
    private static final Identifier HUB_FILE = new Identifier(Identifier.DEFAULT_NAMESPACE, ShopMenus.HUB_PATH);

    public ShopCatalog {
        shops = Map.copyOf(shops);
        documents = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(documents));
        owners = Map.copyOf(owners);
    }

    /** Every limit and stock of every shop. */
    public List<QuotaSpec> quotas() {
        return shops.values().stream().flatMap(shop -> shop.quotas().stream()).toList();
    }

    public static ShopCatalog empty() {
        return new ShopCatalog(Map.of(), Map.of(), Map.of(), null);
    }

    /** Reads and compiles the folder; every defect is appended to {@code problems}. */
    public static ShopCatalog load(Path dataFolder, Predicate<String> materialExists, ToIntFunction<String> maxStack,
                                   List<Problem> problems) {
        return load(dataFolder, materialExists, maxStack, Map.of(), problems);
    }

    public static ShopCatalog load(Path dataFolder, Predicate<String> materialExists, ToIntFunction<String> maxStack,
                                   Map<String, ShopCurrency> currencies, List<Problem> problems) {
        Map<Identifier, Map<String, Object>> files = DefinitionFiles.read(dataFolder.resolve(FOLDER), FOLDER, problems);
        ShopDefinition.Hub hub = ShopDefinition.Hub.DEFAULT;
        Map<Identifier, ShopDefinition> shops = new TreeMap<>();
        for (Map.Entry<Identifier, Map<String, Object>> file : files.entrySet()) {
            if (file.getKey().equals(HUB_FILE)) {
                Result<ShopDefinition.Hub> parsed = ShopParser.parseHub(file.getValue());
                problems.addAll(DefinitionFiles.label(FOLDER, file.getKey(), parsed.problems()));
                hub = parsed.isAccepted() ? parsed.orThrow() : hub;
                continue;
            }
            Result<ShopDefinition> shop = ShopParser.parse(file.getKey(), file.getValue(), materialExists, maxStack, currencies);
            problems.addAll(DefinitionFiles.label(FOLDER, file.getKey(), shop.problems()));
            if (shop.isAccepted()) {
                shops.put(file.getKey(), shop.orThrow());
            }
        }
        return compile(shops, hub);
    }

    /** Compiles parsed shops; the hub exists when at least one shop declares a category. */
    public static ShopCatalog compile(Map<Identifier, ShopDefinition> shops, ShopDefinition.Hub hubSettings) {
        boolean hasHub = shops.values().stream().anyMatch(shop -> shop.category() != null);
        Identifier hubId = hasHub ? ShopMenus.hubId() : null;
        Map<Identifier, Map<String, Object>> documents = new LinkedHashMap<>();
        Map<Identifier, Identifier> owners = new LinkedHashMap<>();
        for (ShopDefinition shop : shops.values()) {
            Identifier back = shop.category() != null ? hubId : null;
            ShopMenus.compile(shop, ShopMenus.Naming.live(back)).forEach((id, document) -> {
                documents.put(id, document);
                owners.put(id, shop.id());
            });
        }
        if (hasHub) {
            documents.put(hubId, ShopMenus.hub(hubSettings, new ArrayList<>(shops.values())));
            owners.put(hubId, HUB_FILE);
        }
        return new ShopCatalog(shops, documents, owners, hubId);
    }

}
