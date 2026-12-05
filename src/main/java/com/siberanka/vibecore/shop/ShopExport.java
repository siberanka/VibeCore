package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

/**
 * Writes a generated shop as normal, editable menu files. The shop menu becomes
 * {@code menus/shop-<shop>.yml} (menu {@code vibecore:shop-<shop>}) and each amount selector {@code menus/shop-<shop>/<entry>.yml}.
 * Existing files are never overwritten, and the shop's open-command is left out so
 * the copy can sit next to the shop it came from without a command conflict.
 */
public final class ShopExport {

    private ShopExport() {
    }

    /**
     * The export has no hub button: the hub disappears with the shop file, and a copy must stay valid on its own.
     *
     * @return file name relative to {@code menus/} to its YAML text, shop menu first
     */
    public static Map<String, String> render(ShopDefinition shop) {
        Map<String, String> files = new LinkedHashMap<>();
        ShopMenus.Naming naming = ShopMenus.Naming.export(null);
        String root = naming.prefix() + shop.id().path();
        ShopMenus.compile(shop, naming).forEach((id, document) -> {
            boolean main = id.path().equals(root);
            files.put(id.path() + ".yml", header(shop, main) + dump(document));
        });
        return files;
    }

    private static String header(ShopDefinition shop, boolean main) {
        return "# Exported from the shop " + shop.id() + ". This file is a normal menu you can edit freely.\n"
                + (main ? "# The shop's open-command was left out; add one here and remove the shop file to replace it.\n"
                + "# {lang:shop.*} placeholders read the bundled messages; replace them with plain text if you like.\n" : "");
    }

    private static String dump(Map<String, Object> document) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndent(2);
        options.setIndicatorIndent(0);
        options.setWidth(120);
        options.setAllowUnicode(true);
        return new Yaml(options).dump(document);
    }

    /**
     * Writes every file atomically below {@code menusFolder}, but only when none of them exists yet.
     *
     * @return the written file names, or the reason nothing was written
     */
    public static Result<List<String>> write(Path menusFolder, Map<String, String> files) {
        List<Path> targets = new ArrayList<>();
        for (String name : files.keySet()) {
            try {
                Path target = AtomicFiles.resolveContained(menusFolder, name);
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                    return Result.rejected("menus/" + name, "exists", "the file already exists and is not replaced");
                }
                targets.add(target);
            } catch (IOException invalid) {
                return Result.rejected("menus/" + name, "path", "the file name is not allowed");
            }
        }
        int index = 0;
        List<Problem> problems = new ArrayList<>();
        for (String content : files.values()) {
            try {
                AtomicFiles.writeString(targets.get(index), content);
            } catch (IOException failure) {
                problems.add(new Problem("menus/" + List.copyOf(files.keySet()).get(index), "io", "could not be written"));
            }
            index++;
        }
        return problems.isEmpty() ? Result.accepted(List.copyOf(files.keySet())) : Result.rejected(problems);
    }
}
