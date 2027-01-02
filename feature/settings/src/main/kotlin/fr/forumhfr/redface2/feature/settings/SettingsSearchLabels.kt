package fr.forumhfr.redface2.feature.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * What the settings search knows about each sub-page. A sub-page is one opaque row of the catalogue:
 * a control it shows is only found if its label is listed here. `SettingsSearchCoverageTest` reads
 * the sub-page sources and fails when a label shown on screen is missing.
 *
 * A control that this device, season or channel never shows must stay out of the results. One that
 * only needs another choice on the same page (category of the start screen, imgur Client-ID) stays in:
 * that page is where the choice is made.
 */
@Composable
internal fun searchTerms(@StringRes labels: List<Int>, synonyms: List<String> = emptyList()): List<String> =
    synonyms + labels.map { stringResource(it) }

internal val DISPLAY_SYNONYMS = listOf(
    "taille",
    "taille de police",
    "image",
    "images",
    "rayon",
    "90",
    "95",
    "99",
    "100",
    "sombre",
    "clair",
    "barre du bas",
    "barre système",
    "onglets",
    "afficher les libellés",
    "immersif",
    "citer",
    "smiley",
)

internal val DISPLAY_LABELS = listOf(
    R.string.settings_theme_title,
    R.string.settings_theme_light,
    R.string.settings_theme_system,
    R.string.settings_theme_dark,
    R.string.settings_display_title,
    R.string.settings_display_density_comfort,
    R.string.settings_display_density_compact,
    R.string.settings_display_font_scale_intro,
    R.string.settings_display_font_scale_small,
    R.string.settings_display_font_scale_medium,
    R.string.settings_display_font_scale_large,
    R.string.settings_post_line_spacing_title,
    R.string.settings_post_line_spacing_tight,
    R.string.settings_post_line_spacing_normal,
    R.string.settings_post_line_spacing_airy,
    R.string.settings_post_actions_search_buttons,
    R.string.settings_post_actions_search_actions,
    R.string.settings_post_actions_placement,
    R.string.settings_post_actions_format,
    R.string.settings_post_actions_description,
    R.string.settings_post_actions_top,
    R.string.settings_post_actions_bottom,
    R.string.settings_post_actions_both,
    R.string.settings_post_actions_text,
    R.string.settings_post_actions_icons,
    R.string.settings_quotes_replace_reply_title,
    R.string.settings_quotes_replace_reply_description,
    R.string.settings_neighbour_images_title,
    R.string.settings_neighbour_images_hint,
    R.string.settings_neighbour_images_never,
    R.string.settings_neighbour_images_wifi,
    R.string.settings_neighbour_images_always,
    R.string.settings_display_post_image_max_width_title,
    R.string.settings_display_post_image_max_width_90,
    R.string.settings_display_post_image_max_width_95,
    R.string.settings_display_post_image_max_width_99,
    R.string.settings_display_post_image_max_width_100,
    R.string.settings_display_post_image_corners_title,
    R.string.settings_display_post_image_corners_rounded,
    R.string.settings_display_post_image_corners_soft,
    R.string.settings_display_post_image_corners_square,
    R.string.settings_display_smiley_decoration_title,
    R.string.settings_display_smiley_decoration_none,
    R.string.settings_display_smiley_decoration_outline,
    R.string.settings_display_smiley_decoration_separators,
    R.string.settings_display_nav_bar_section_title,
    R.string.settings_display_nav_bar_labels_title,
    R.string.settings_display_fullscreen_title,
    R.string.settings_display_hide_nav_bar_title,
    R.string.settings_display_immersive_back_button_title,
    R.string.settings_display_nav_bar_reveal_intro,
    R.string.settings_display_nav_bar_reveal_manual,
    R.string.settings_display_nav_bar_reveal_at_bottom,
    R.string.settings_display_nav_bar_reveal_on_scroll_up,
)

internal val COLORS_SYNONYMS = listOf(
    "hexa", "hexadécimal", "fond", "gris", "noir", "OLED", "AMOLED", "teinte", "contraste", "luminosité",
)

internal val COLORS_LABELS = listOf(
    R.string.settings_theme_title,
    R.string.settings_theme_light,
    R.string.settings_theme_system,
    R.string.settings_theme_dark,
    R.string.settings_colors_post_header_title,
    R.string.settings_colors_post_header_subtle,
    R.string.settings_colors_post_header_vivid,
    R.string.settings_colors_accent_title,
    R.string.settings_colors_accent_rose,
    R.string.settings_colors_accent_rouge_redface1,
    R.string.settings_colors_accent_blue,
    R.string.settings_colors_accent_green,
    R.string.settings_colors_accent_violet,
    R.string.settings_colors_accent_orange,
    R.string.settings_colors_accent_teal,
    R.string.settings_colors_accent_neutral,
    R.string.settings_colors_custom_label,
    R.string.settings_colors_surface_title,
    R.string.settings_colors_light_surface_title,
    R.string.settings_colors_dark_surface_title,
    R.string.settings_colors_surface_material_tinted,
    R.string.settings_colors_surface_white,
    R.string.settings_colors_surface_redface1_gray,
    R.string.settings_colors_dark_black,
    R.string.settings_colors_dark_grey,
    R.string.settings_colors_dark_brightness,
    R.string.settings_colors_darker,
    R.string.settings_colors_lighter,
    R.string.settings_colors_dark_value,
    R.string.settings_colors_dark_tint,
    R.string.settings_colors_dark_reset,
)

internal val APP_ICON_SYNONYMS = listOf("icône", "lanceur", "launcher", "logo", "application", "RF1")

internal val APP_ICON_LABELS = listOf(
    R.string.settings_display_launcher_icon_classic,
    R.string.settings_display_launcher_icon_rf1,
)

internal val BLACKLIST_SYNONYMS = listOf(
    "blacklist",
    "ignoré",
    "ignorer",
    "liste d'ignorés",
    "masquer",
    "masqués",
    "utilisateurs",
    "liste noire",
)

internal val BLACKLIST_LABELS = listOf(R.string.settings_blacklist_add_label)

internal val PROXY_SYNONYMS = listOf("proxy", "réseau", "host", "port")

internal val PROXY_LABELS = listOf(
    R.string.settings_proxy_title,
    R.string.settings_proxy_enabled,
    R.string.settings_proxy_host,
    R.string.settings_proxy_port,
    R.string.settings_proxy_username,
    R.string.settings_proxy_password,
)

internal val MAINTENANCE_SYNONYMS =
    listOf("cache", "vider", "images", "topics", "ignorer le cache topic", "debug", "trafic")

internal val MAINTENANCE_LABELS = listOf(
    R.string.settings_clear_topic_cache_button,
    R.string.settings_clear_image_cache_button,
    R.string.settings_ignore_topic_cache_title,
    R.string.network_stats_title,
)

internal val IMAGES_SYNONYMS = listOf("images", "hébergeur", "imgur", "diberie", "upload", "insertion")

internal val IMAGES_LABELS = listOf(
    R.string.settings_upload_provider_title,
    R.string.settings_upload_provider_diberie,
    R.string.settings_upload_provider_imgur,
    R.string.settings_upload_imgur_client_id_label,
    R.string.settings_image_insert_title,
    R.string.settings_image_insert_full,
    R.string.settings_image_insert_linked,
    R.string.settings_image_insert_reduced,
    R.string.settings_my_images_title,
)

internal val ACCOUNT_SYNONYMS = listOf("compte", "hfr", "profil", "à propos")

internal val ACCOUNT_LABELS = listOf(
    R.string.settings_about_version,
    R.string.settings_about_report,
)

/** The page belongs to `:feature:flags`, out of reach of the coverage test. */
internal val DIAGNOSTICS_SYNONYMS = listOf(
    "diagnostics",
    "actualisation expérimentale des drapeaux",
    "socle",
    "requête unique seule",
    "requête unique d'abord, puis catégories",
    "reprise applicative",
    "tester la connexion",
    "support",
)

internal val START_SCREEN_SYNONYMS = listOf("démarrage", "écran", "onglet", "lancement", "catégorie")

internal val START_SCREEN_LABELS = listOf(
    R.string.settings_start_screen_category_label,
    R.string.settings_start_screen_category_root,
)
