package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.shop.ShopCurrency;
import java.math.BigDecimal;
import java.util.Map;
import net.kyori.adventure.text.minimessage.MiniMessage;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Menu text placeholders written with braces, expanded before MiniMessage:
 * <ul>
 *   <li>{@code {page}}, {@code {pages}}: 1-based page and page count</li>
 *   <li>{@code {qty}}: the session quantity of an amount selector</li>
 *   <li>{@code {price:N}}: N formatted for the viewer's language</li>
 *   <li>{@code {cost:N}}, {@code {items:N}}: N times the session quantity, formatted</li>
 *   <li>{@code {item:material}}: the item's translated name</li>
 *   <li>{@code {lang:shop.key|a|b}}: a bundled or overridden message whose {@code {0}} to {@code {3}} are replaced</li>
 *   <li>{@code {quota:left:shop/entry/buy}}, {@code max} and {@code reset}: what is left of a shop limit or
 *       stock for the viewer, its size, and the time until it resets (empty when it never does)</li>
 * </ul>
 * Numbers and keys are validated tokens, so nothing typed by a player can
 * ever reach the expanded text.
 */
public final class MenuPlaceholders {

    /** Values a template may use. {@code lang} and {@code itemName} may be null in contexts without them. */
    public record Context(int page, int pages, int quantity, String locale,
                          Function<String, String> lang, Function<String, String> itemName,
                          Function<String, String> quota, Map<String, ShopCurrency> currencies) {

        public Context(int page, int pages, int quantity, String locale, Function<String, String> lang,
                       Function<String, String> itemName, Function<String, String> quota) {
            this(page, pages, quantity, locale, lang, itemName, quota, Map.of());
        }

        public static final Context NONE = new Context(1, 1, 1, "en", key -> null, key -> key, key -> "");

        public Context(int page, int pages, int quantity, String locale, Function<String, String> lang,
                       Function<String, String> itemName) {
            this(page, pages, quantity, locale, lang, itemName, key -> "");
        }
    }

    private static final String NUMBER = "[0-9]{1,10}(?:\\.[0-9]{1,2})?";
    private static final Pattern LANG = Pattern.compile("\\{lang:(shop\\.[a-z0-9.-]{1,60})((?:\\|[A-Za-z0-9_.,/-]{0,64}){0,4})\\}");
    private static final Pattern NUMBERED = Pattern.compile("\\{(price|cost|items):(" + NUMBER + ")(?:/([a-z0-9_-]{1,32}))?\\}");
    private static final Pattern CURRENCY = Pattern.compile("\\{currency:([a-z0-9_-]{1,32})}");
    private static final Pattern ITEM = Pattern.compile("\\{item:([a-z0-9_]{1,64})\\}");
    private static final Pattern QUOTA = Pattern.compile("\\{quota:((?:left|max|reset):[a-z0-9_./-]{1,120})\\}");
    private static final Pattern ARGUMENT = Pattern.compile("\\{([0-3])\\}");

    private MenuPlaceholders() {
    }

    public static String expand(String template, Context context) {
        if (template.indexOf('{') < 0) {
            return template;
        }
        String text = template;
        for (int round = 0; round < 2 && text.contains("{lang:"); round++) {
            text = LANG.matcher(text).replaceAll(match -> Matcher.quoteReplacement(language(match, context)));
        }
        text = text.replace("{page}", Integer.toString(context.page()))
                .replace("{pages}", Integer.toString(context.pages()))
                .replace("{qty}", Integer.toString(context.quantity()));
        text = NUMBERED.matcher(text).replaceAll(match -> {
            BigDecimal value = new BigDecimal(match.group(2));
            if (!match.group(1).equals("price")) {
                value = value.multiply(BigDecimal.valueOf(context.quantity()));
            }
            var currency = context.currencies().get(match.group(3) == null ? ShopCurrency.DEFAULT_ID : match.group(3));
            String formatted = currency == null || match.group(1).equals("items")
                    ? MoneyFormat.format(value, context.locale())
                    : MiniMessage.miniMessage().escapeTags(currency.symbol())
                            + MoneyFormat.format(value, context.locale(), currency.decimals());
            return Matcher.quoteReplacement(formatted);
        });
        text = CURRENCY.matcher(text).replaceAll(match -> {
            var currency = context.currencies().getOrDefault(match.group(1), ShopCurrency.DEFAULT);
            return Matcher.quoteReplacement(MiniMessage.miniMessage().escapeTags(currency.name()));
        });
        text = QUOTA.matcher(text).replaceAll(match ->
                Matcher.quoteReplacement(context.quota().apply(match.group(1))));
        return ITEM.matcher(text).replaceAll(match ->
                Matcher.quoteReplacement(context.itemName().apply(match.group(1))));
    }

    private static String language(java.util.regex.MatchResult match, Context context) {
        String template = context.lang().apply(match.group(1));
        if (template == null) {
            return "";
        }
        String[] arguments = match.group(2).isEmpty() ? new String[0] : match.group(2).substring(1).split("\\|", -1);
        return ARGUMENT.matcher(template).replaceAll(slot -> {
            int index = Integer.parseInt(slot.group(1));
            return Matcher.quoteReplacement(index < arguments.length ? arguments[index] : "");
        });
    }
}
