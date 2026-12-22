// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketSettingsGroup.java
// Java / Android API 26+ / Which settings stand together on the Locket Patches screen, and in which order

package app.zaxor.extension.locket;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static app.zaxor.extension.locket.LocketPatchFeature.*;

/**
 * Foldable groups of the settings screen. A feature that no group names, for example one that a later version
 * adds, is shown in {@link #SYSTEM}.
 */
enum LocketSettingsGroup {
    CAPTURE(Area.CAMERA, "ic_photo_camera", "Chụp ảnh", "Taking photos",
            "Tốc độ và độ nét, lưới, thước cân bằng, tiếng chụp, chụp từ xa",
            "Speed and sharpness, grid, level, shutter sound, remote shutter",
            FASTER_PHOTO_FALLBACK, FAST_CAMERA, PREVENT_DOUBLE_SHUTTER, DEFAULT_BACK_CAMERA, UNMIRROR_SELFIE,
            CAMERA_ORIENTATION_ROTATION, CAMERA_GRID_OVERLAY, VIRTUAL_HORIZON_HUD, FORCE_SILENT_SHUTTER,
            MECHANICAL_SHUTTER_SOUND, CAMERA_GESTURES_REMOTE, CAMERA_ROLL_HOME_PREVIEW),
    ZOOM(Area.CAMERA, "ic_expand_content", "Zoom & tiêu cự", "Zoom & focal lengths",
            "Hàng tiêu cự, bánh xoay, phím âm lượng, hẹn giờ",
            "Focal length row, dial, volume keys, self-timer",
            INTERACTIVE_ZOOM_PICKER, ZOOM_TAP_STOPS, ALWAYS_SHOW_ZOOM_BUTTON, VOLUME_ZOOM_AND_TIMER),
    LIGHT(Area.CAMERA, "ic_flash_small", "Ánh sáng & đèn", "Light & flash",
            "Độ sáng ảnh (EV), chụp đêm, đèn selfie, đèn chiếu liên tục",
            "Exposure (EV), night shots, selfie light, steady torch",
            CAMERA_EXPOSURE_FOCUS, NIGHT_BOOST_OPTICAL_PRO, SELFIE_SCREEN_FLASH, CAMERA_BRIGHTNESS_BOOST,
            ALWAYS_ON_TORCH),
    COLOR(Area.CAMERA, "ic_sparkle", "Bộ lọc & màu", "Filters & color",
            "Bộ lọc camera, chỉnh màu, 3D LUT, hiệu ứng phim và ống kính",
            "Camera filters, color tone, 3D LUT, film and lens effects",
            LIVE_CAMERA_FILTERS, PRO_COLOR_TONE_STUDIO, CUSTOM_LUT_3D_STUDIO, CINEMA_FILM_FX, OPTICAL_LENS_FX),
    STUDIO(Area.CAMERA, "ic_pencil", "Khung, ghép ảnh & chỉnh sửa", "Frames, collages & editing",
            "Khung Leica, dấu ngày, chữ ký, camera kép, photobooth, vẽ, sticker",
            "Leica frame, date stamp, signature, dual camera, photo booth, drawing, stickers",
            PRO_CAMERA_STUDIO, RETRO_DATE_STAMP, EXIF_WATERMARK_SIGNATURE, LIVE_DYNAMIC_BADGES, DUAL_CAMERA_PIP,
            HALF_FRAME_DIPTYCH, BURST_PHOTOBOOTH_LIVE, DOODLE_BLUR_EDITOR, STICKER_OVERLAY_EDITOR,
            TEXT_STATUS_STUDIO),

    QUALITY(Area.SHARE, "ic_photo_library", "Chất lượng khi gửi", "Sending quality",
            "Cỡ và chất lượng ảnh, độ phân giải video, không cắt vuông",
            "Photo size and quality, video resolution, no square crop",
            HIGH_QUALITY_MEDIA, FORCE_JPEG_UPLOADS, NO_CROP_GALLERY_FIT, UPLOAD_SIZE_DEBUG),
    VIDEO(Area.SHARE, "ic_videocam", "Video", "Video",
            "Gửi từ thư viện, âm thanh, tốc độ, nhạc nền, tự phát",
            "Library upload, sound, speed, music, autoplay",
            VIDEO_UPLOAD, MICROPHONE_AUDIO, VIDEO_SPEED_AND_MUTE, VIDEO_BGM_VOICE_FX, VIDEO_FILTERS_AND_STAMP,
            BOOMERANG_SLIDESHOW, VIDEO_PASSTHROUGH, VIDEO_PLAYBACK_CONTROL, LINK_PLAYER),
    CAPTIONS(Area.SHARE, "ic_captions", "Chú thích", "Captions",
            "Mẫu chữ, nhạc đang nghe, thời tiết, vị trí, bình chọn",
            "Templates, now playing, weather, location, polls",
            UNLIMITED_CAPTIONS, LINK_CAPTION, UNLOCK_OVERLAYS, GRANULAR_CAPTION_FILTERS, VIETNAMESE_CAPTION_PRESETS,
            CAPTION_TEMPLATES_STUDIO, POLL_STREAK_ZODIAC_CAPTIONS, LIVE_NOW_PLAYING_SYNC, MUSIC_CAPTION_SPOOFER,
            WEATHER_LOCATION_SPOOFER, FIX_WEATHER_LOCATION_OVERLAYS, ZODIAC_SEASON_SPOOFER),
    SAVING(Area.SHARE, "ic_save", "Lưu & chia sẻ", "Saving & sharing",
            "Tự lưu ảnh, tải hàng loạt, bản nháp, hẹn giờ đăng",
            "Auto-save, bulk download, drafts, scheduled posts",
            SAVE_MOMENTS, AUTO_SAVE_SENT_MOMENTS, AUTO_SAVE_VIP_MOMENTS, BULK_SAVE_MOMENTS, FULL_RES_AVATAR_SAVE,
            LOCAL_DRAFTS_VAULT, SCHEDULED_LOCKET_QUEUE, STORY_CARD_STUDIO, REMOVE_WATERMARKS),

    HISTORY(Area.LOCKET, "ic_nav_calendar", "Lịch sử & kỷ niệm", "History & memories",
            "Cuộn mượt, giờ chính xác, tìm kiếm, lịch ký ức, thống kê",
            "Smooth scrolling, exact times, search, memories, statistics",
            IOS_SMOOTH_HISTORY_BOOST, FLASHLIST_GALLERY, HISTORY_CACHE_AND_EVENTS, EXACT_TIMESTAMPS,
            KEEP_DELETED_MOMENTS, MOMENT_SEARCH_VAULT, MEMORIES_CALENDAR_FAVORITES, MONTHLY_REWIND_247,
            UNLOCK_CATCH_UP, LOCKET_WRAPPED_STATS, COPY_TEXT, HIDE_HISTORY_FRIEND_CARD),
    CHAT(Area.LOCKET, "ic_message_bubble", "Trò chuyện & biểu cảm", "Chat & reactions",
            "Chống thu hồi, thu hồi mọi lúc, xuất tin nhắn, nhóm, emoji",
            "Anti-unsend, unsend anytime, export, groups, emoji",
            ANTI_UNSEND, UNSEND_DELETE, CHAT_PHOTO_LINK, CHAT_EXPORT, CUSTOM_QUICK_REACTIONS, UNLOCK_GROUPS_ROLLCALL,
            HIDE_ROLLCALL_BANNERS),
    FRIENDS(Area.LOCKET, "ic_people", "Bạn bè & thông báo", "Friends & notifications",
            "Danh sách người nhận, ẩn bạn, tắt thông báo, nhắc chuỗi, mã QR",
            "Recipient lists, hide friends, mute notifications, streak reminders, QR code",
            SEND_LISTS, LOCAL_FRIEND_MUTE, FRIEND_NOTIF_MUTE, STREAK_NUDGE_SILENCER, GHOST_FRIENDS_RADAR, UNLOCK_QR_CODE,
            USERNAME_LOOKUP_BYPASS, ACCOUNT_EXPORT_LINK),
    PRIVACY(Area.LOCKET, "ic_shield_locked", "Riêng tư & khóa", "Privacy & lock",
            "Xem ẩn danh, khóa ứng dụng, ẩn nội dung, chặn theo dõi",
            "Ghost mode, app lock, hidden content, no tracking",
            GHOST_MODE, CHAT_GHOST_MODE, APP_CHAT_LOCK, PANIC_PRIVACY_SHIELD, NOTIFICATION_PRIVACY_SHIELD,
            RECENTS_PRIVACY_SHIELD, SCREENSHOT_PRIVACY, PRIVACY_EXIF_SCRUBBER, DISABLE_TRACKING),

    APPEARANCE(Area.APP, "ic_gold_heart", "Gold & giao diện", "Gold & appearance",
            "Locket Gold, màu chủ đề, nền đen, phông chữ, biểu tượng",
            "Locket Gold, theme color, black backdrop, font, app icon",
            UNLOCK_GOLD, GOLD_RING, GOLD_BADGE, CELEBRITY_STAR_BADGE, CUSTOM_GOLD_COLOR, AMOLED_BACKDROP_THEME,
            BACKGROUND_BLUR, CUSTOM_APP_FONT, APP_ICON_STUDIO, NATIVE_UX_POLISH_PACK),
    WIDGETS(Area.APP, "ic_widget_preview_static", "Widget & lối tắt", "Widgets & shortcuts",
            "Giờ & thời tiết, bo góc, viền theo người, khung ảnh, làm mới widget",
            "Clock & weather, corners, friend colors, frames, widget refresh",
            WIDGET_STYLE, WIDGET_CONTROL, CLEAN_MINIMAL_WIDGET, VIP_WIDGET_STUDIO, WIDGET_PRO_ENCRYPTED_BACKUP,
            QUICK_TILE_SHORTCUTS),
    SYSTEM(Area.APP, "ic_settings", "Ứng dụng & hệ thống", "App & system",
            "Quảng cáo, cập nhật, tab mở đầu, tần số quét, rung, đăng nhập",
            "Ads, updates, start tab, refresh rate, haptics, sign-in",
            REMOVE_ADS, HIDE_UPSELLS, BYPASS_UPDATES, DEFAULT_START_TAB, HIGH_REFRESH_RATE, KEEP_SCREEN_AWAKE,
            DISABLE_HAPTICS, SHOW_EMAIL_LOGIN, BYPASS_RECAPTCHA_GATES, REMOTE_CONFIG_EXPLORER),
    BUILT_IN(Area.APP, "ic_checkmark", "Gắn sẵn trong bản vá", "Built into the app",
            "Luôn chạy, không có gì để chỉnh",
            "Always on, nothing to adjust",
            SMOOTH_CAMERA_RENDER, CAP_CAMERA_PHOTO_RESOLUTION, EXTRA_CAPTION_PRESETS, FIX_HISTORY_REACTIONS,
            KEEP_REACTION_ANIMATIONS, SHOW_USERNAMES, CUSTOM_APP_NAME, BYPASS_SSL_PINNING,
            DISABLE_PLAY_STORE_UPDATES);

    enum Area {
        CAMERA("CAMERA", "CAMERA"),
        SHARE("GỬI & LƯU", "SEND & SAVE"),
        LOCKET("TRONG LOCKET", "INSIDE LOCKET"),
        APP("ỨNG DỤNG", "APP");

        private final String vi;
        private final String en;

        Area(String vi, String en) {
            this.vi = vi;
            this.en = en;
        }

        String title() {
            return LocketI18n.tr(vi, en);
        }
    }

    final Area area;
    final String icon;
    final String titleVi;
    final String titleEn;
    final String subtitleVi;
    final String subtitleEn;
    private final List<LocketPatchFeature> named;

    LocketSettingsGroup(Area area, String icon, String titleVi, String titleEn, String subtitleVi, String subtitleEn,
                        LocketPatchFeature... features) {
        this.area = area;
        this.icon = icon;
        this.titleVi = titleVi;
        this.titleEn = titleEn;
        this.subtitleVi = subtitleVi;
        this.subtitleEn = subtitleEn;
        this.named = Collections.unmodifiableList(Arrays.asList(features));
    }

    String title() {
        return LocketI18n.tr(titleVi, titleEn);
    }

    String subtitle() {
        return LocketI18n.tr(subtitleVi, subtitleEn);
    }

    /** Every feature of the registry exactly once, in display order. */
    static Map<LocketSettingsGroup, List<LocketPatchFeature>> arrange() {
        Map<LocketPatchFeature, LocketSettingsGroup> groupOf = new EnumMap<>(LocketPatchFeature.class);
        Map<LocketSettingsGroup, List<LocketPatchFeature>> arranged = new LinkedHashMap<>();
        for (LocketSettingsGroup group : values()) {
            List<LocketPatchFeature> features = new ArrayList<>();
            for (LocketPatchFeature feature : group.named) {
                if (groupOf.put(feature, group) == null) {
                    features.add(feature);
                }
            }
            arranged.put(group, features);
        }
        for (LocketPatchFeature feature : LocketPatchFeature.values()) {
            if (!groupOf.containsKey(feature)) {
                arranged.get(SYSTEM).add(feature);
            }
        }
        return arranged;
    }
}
