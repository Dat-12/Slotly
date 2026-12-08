package com.dtd.slotly.core

/**
 * Danh sách môn học theo cấp (Chương trình GDPT 2018), đúng thứ tự sếp đưa.
 * UI chip môn đọc từ đây; cấp lưu DataStore dưới dạng số 1/2/3.
 */
enum class EducationLevel(val label: String, val subjects: List<String>) {
    CAP_1("Cấp 1 – Tiểu học", listOf(
        "Tiếng Việt", "Toán", "Ngoại ngữ", "Đạo đức", "Tự nhiên và Xã hội",
        "Lịch sử", "Địa lí", "Khoa học", "Tin học", "Công nghệ",
        "Giáo dục thể chất", "Âm nhạc", "Mĩ thuật", "Hoạt động trải nghiệm",
        "Tiếng dân tộc thiểu số",
    )),
    CAP_2("Cấp 2 – Trung học cơ sở", listOf(
        "Ngữ văn", "Toán", "Ngoại ngữ", "Giáo dục công dân", "Lịch sử", "Địa lí",
        "Vật lí", "Hóa học", "Sinh học", "Công nghệ", "Tin học", "Giáo dục thể chất",
        "Âm nhạc", "Mĩ thuật", "Hoạt động trải nghiệm, hướng nghiệp",
        "Nội dung giáo dục của địa phương", "Tiếng dân tộc thiểu số",
    )),
    CAP_3("Cấp 3 – Trung học phổ thông", listOf(
        "Ngữ văn", "Toán", "Ngoại ngữ", "Lịch sử", "Giáo dục thể chất",
        "Giáo dục quốc phòng và an ninh", "Hoạt động trải nghiệm, hướng nghiệp",
        "Nội dung giáo dục của địa phương", "Vật lí", "Hóa học", "Sinh học", "Địa lí",
        "Giáo dục kinh tế và pháp luật", "Tin học", "Công nghệ", "Âm nhạc", "Mĩ thuật",
        "Tiếng dân tộc thiểu số",
    ));

    companion object {
        /** Từ số lưu DataStore (1/2/3); giá trị lạ rớt về CAP_3. */
        fun fromNumber(n: Int): EducationLevel =
            entries.firstOrNull { it.ordinal + 1 == n } ?: CAP_3
    }
}
