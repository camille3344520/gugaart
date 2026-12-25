package com.gugugaga.ds.icons

import org.jetbrains.compose.resources.DrawableResource










public object GuguIconFiles {




    public fun nameOf(icon: GuguIcon, filled: Boolean = false): String? = when (icon) {
        GuguIcon.Play -> "play-filled"
        GuguIcon.Pause -> "pause"
        GuguIcon.SkipBack -> "skip-back"
        GuguIcon.SkipForward -> "skip-forward"
        GuguIcon.Rewind -> "rewind"
        GuguIcon.FastForward -> "fast-forward"
        GuguIcon.Wifi -> "wifi"
        GuguIcon.Bluetooth -> "bluetooth"
        GuguIcon.Radio -> "radio"
        GuguIcon.Moon -> "moon"
        GuguIcon.Sun -> "sun"
        GuguIcon.Contrast -> "contrast"
        GuguIcon.Droplet -> "droplet"
        GuguIcon.AppWindow -> "app-window"
        GuguIcon.LayoutGrid -> "layout-grid"
        GuguIcon.Volume2 -> "volume-2"
        GuguIcon.Monitor -> "monitor"
        GuguIcon.ArrowLeft -> "arrow-left"
        GuguIcon.ChevronLeft -> "chevron-left"
        GuguIcon.ChevronRight -> "chevron-right"
        GuguIcon.ChevronDown -> "chevron-down"
        GuguIcon.ChevronUp -> "chevron-up"
        GuguIcon.Check -> "check"
        GuguIcon.X -> "x"
        GuguIcon.Plus -> "plus"
        GuguIcon.Minus -> "minus"
        GuguIcon.Search -> "search"
        GuguIcon.House -> "house"
        GuguIcon.History -> "history"
        GuguIcon.Server -> "server"
        GuguIcon.Settings -> "settings"
        GuguIcon.Menu -> "menu"
        GuguIcon.Ellipsis -> "ellipsis"
        GuguIcon.Heart -> if (filled) "heart-filled" else "heart"
        GuguIcon.Eye -> "eye"
        GuguIcon.EyeOff -> "eye-off"
        GuguIcon.CircleCheck -> "circle-check"
        GuguIcon.Film -> "film"
        GuguIcon.AudioLines -> "audio-lines"
        GuguIcon.Captions -> "captions"
        GuguIcon.Star -> "star"
        GuguIcon.Info -> "info"
        GuguIcon.TriangleAlert -> "triangle-alert"
        GuguIcon.CircleX -> "circle-x"
        GuguIcon.Trash -> "trash"
        GuguIcon.ExternalLink -> "external-link"
        GuguIcon.Palette -> "palette"
        GuguIcon.Gauge -> "gauge"
        GuguIcon.Tv -> "tv"
        GuguIcon.Clapperboard -> "clapperboard"
        GuguIcon.UserRound -> "user-round"
        GuguIcon.Users -> "users"
        GuguIcon.LogOut -> "log-out"
        GuguIcon.Globe -> "globe"
        GuguIcon.Zap -> "zap"
        GuguIcon.Shuffle -> "shuffle"
        GuguIcon.SlidersHorizontal -> "sliders-horizontal"
        GuguIcon.ListVideo -> "list-video"
        GuguIcon.Layers -> "layers"
        GuguIcon.Image -> "image"
        GuguIcon.FolderOpen -> "folder-open"
        GuguIcon.Pencil -> "pencil"
        GuguIcon.Copy -> "copy"
        GuguIcon.RefreshCw -> "refresh-cw"
        GuguIcon.Lock -> "lock"
        GuguIcon.Calendar -> "calendar"
        GuguIcon.Clock -> "clock"
        GuguIcon.ThumbsUp -> "thumbs-up"
        GuguIcon.ThumbsDown -> "thumbs-down"
        GuguIcon.Music -> "music"
        GuguIcon.Video -> "video"
        GuguIcon.Puzzle -> "puzzle"
        GuguIcon.ScrollText -> "scroll-text"
        GuguIcon.ShieldAlert -> "shield-alert"
        GuguIcon.Plug -> "plug"
        GuguIcon.Airplay -> "airplay"
        GuguIcon.Keyboard -> "keyboard"
        GuguIcon.Sparkles -> "sparkles"
        GuguIcon.Archive -> "archive"
        GuguIcon.LogIn -> "log-in"
        GuguIcon.User -> "user"
        GuguIcon.Compass -> "compass"
        GuguIcon.SearchX -> "search-x"
        GuguIcon.CalendarDays -> "calendar-days"
        GuguIcon.ArrowUpDown -> "arrow-up-down"
        GuguIcon.List -> "list"
        GuguIcon.RotateCw -> "rotate-cw"
        GuguIcon.PanelLeft -> "panel-left"
        GuguIcon.Camera -> "camera"
        GuguIcon.Pin -> "pin"
        GuguIcon.Maximize -> "maximize"
        GuguIcon.Minimize -> "minimize"

        GuguIcon.Danmaku -> "danmaku"
        GuguIcon.DanmakuOff -> "danmaku-off"
        GuguIcon.Replay10 -> "replay-10"
        GuguIcon.Forward10 -> "forward-10"
        GuguIcon.Aspect -> "aspect"
        GuguIcon.QualityAuto -> "quality-auto"
        GuguIcon.Repeat -> "repeat"

        GuguIcon.PanelsTopLeft,
        GuguIcon.EllipsisVertical,
        GuguIcon.RotateCcw,
        GuguIcon.MessageSquareText,
        GuguIcon.MessageSquareOff,
        GuguIcon.Bell,
        GuguIcon.Download,
        GuguIcon.Cloud,
        GuguIcon.MonitorSmartphone,
        GuguIcon.ArrowLeftRight,
        GuguIcon.OctagonAlert,
        GuguIcon.PinOff,
        GuguIcon.ArrowLeftToLine,
        GuguIcon.ArrowRightToLine,
        -> null
    }


    public val KEPT_LUCIDE: Set<GuguIcon> = GuguIcon.entries.filter { nameOf(it) == null }.toSet()
}





public fun guguIconDrawable(icon: GuguIcon, filled: Boolean = false): DrawableResource? =
    GuguIconFiles.nameOf(icon, filled)?.let { GUGU_ICON_DRAWABLES[it] }


public fun guguIconDrawable(name: String): DrawableResource? = GUGU_ICON_DRAWABLES[name]
