package com.wherepaid.app.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * S-09 칭호 카드 시안 8종("칭호 카드 시안 8종 · 공통 디자인")의 색. 카드마다 묶어 둔다.
 * 공유 이미지는 카드 고유의 색을 쓰므로 앱 테마([WherePaidColors])와 따로 둔다.
 */
object TitleCardColors {
    val white = Color(0xFFFFFFFF)
    val black = Color(0xFF15120F)

    /** 1 · 노을: 위 주황 → 아래 보라 그라데이션, 흰 핀. */
    object Sunset {
        val top = Color(0xFFCF5B3E)
        val middle = Color(0xFF9A5AB8)
        val bottom = Color(0xFF5A4FD8)
        val glow = Color(0xFFF08A5D)
        val pinDot = Color(0xFFD9573A)
    }

    /** 2 · 이달의 스탬프: 크림 종이, 붉은 도장. */
    object Stamp {
        val paper = Color(0xFFF4ECDF)
        val line = Color(0xFFBFB29E)
        val ink = Color(0xFFB4432E)
        val text = Color(0xFF2A2521)
        val subText = Color(0xFF6F665C)
    }

    /** 3 · 네온 나이트: 검은 바탕, 주황→분홍 네온 글자. */
    object Neon {
        val background = Color(0xFF0E0C12)
        val glow = Color(0xFF7A3A24)
        val ring = Color(0xFFFFFFFF)
        val core = Color(0xFFFF7A45)
        val coreLight = Color(0xFFFFD3BD)
        val textStart = Color(0xFFFF8A5B)
        val textEnd = Color(0xFFFF4F9A)
        val subText = Color(0xFFB9B3BF)
    }

    /** 4 · 거대 타이포: 벽돌색 바탕, 큰 동네 이름, 검은 아래 띠. */
    object Giant {
        val background = Color(0xFFBA4A30)
        val title = Color(0xFF1C1513)
        val bar = Color(0xFF1A1412)
        val barAccent = Color(0xFFF2905F)
    }

    /** 5 · 핀 스티커: 노란 바탕, 검은 테두리 스티커. */
    object PinSticker {
        val background = Color(0xFFF7D96B)
        val dot = Color(0xFFD9B94A)
        val pin = Color(0xFFEE7B5C)
        val burst = Color(0xFFF06A9C)
        val outline = Color(0xFF15120F)
    }

    /** 6 · 소프트 글래스: 복숭아·라벤더·민트 파스텔, 반투명 카드. */
    object Soft {
        val top = Color(0xFFF7CDBD)
        val middle = Color(0xFFF8EEF3)
        val bottom = Color(0xFFDCD2F7)
        val mint = Color(0xFFCDEFE0)
        val peachOrb = Color(0xFFF2A388)
        val lavenderOrb = Color(0xFFC3B6F2)
        val mintOrb = Color(0xFFA9E2C8)
        val glass = Color(0xFFFFFFFF)
        val pin = Color(0xFFE8664A)
        val text = Color(0xFF231F2A)
        val subText = Color(0xFF6E6878)
    }

    /** 7 · 영수증: 베이지 바탕 위 흰 영수증. */
    object Receipt {
        val background = Color(0xFFE6E1D8)
        val paper = Color(0xFFFDFCF8)
        val shadow = Color(0xFF8C8475)
        val text = Color(0xFF1F1C19)
        val subText = Color(0xFF6E685F)
    }

    /** 8 · 미니멀: 미색 바탕, 가는 선, 붉은 점. */
    object Minimal {
        val background = Color(0xFFF5F3EF)
        val line = Color(0xFF1F1C19)
        val text = Color(0xFF1F1C19)
        val subText = Color(0xFF8A847B)
        val accent = Color(0xFFC8462B)
    }
}
