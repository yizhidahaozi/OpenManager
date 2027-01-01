/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import java.util.Locale

/** What the person reads, in the languages of the app: English, Spanish, Chinese, Russian, Portuguese, Indonesian and Vietnamese. */
internal enum class Texts(private vararg val texts: String) {
    RECEIVE("Receive", "Recibir", "接收", "Приём", "Receber", "Terima", "Nhận"),
    RECEIVE_OFF("Turn it on so that the others can send you files. You are asked before anything is saved.", "Actívalo para que los demás puedan enviarte archivos. Se te pregunta antes de guardar nada.", "开启后其他设备可以向你发送文件。保存前会先询问你。", "Включите, чтобы другие могли отправлять вам файлы. Перед сохранением вас спросят.", "Ative para que os outros possam enviar arquivos a você. Nada é salvo sem perguntar antes.", "Nyalakan agar perangkat lain bisa mengirim file kepada Anda. Anda ditanya sebelum apa pun disimpan.", "Bật để các thiết bị khác gửi tệp cho bạn. Bạn sẽ được hỏi trước khi lưu."),
    LISTENING("Ready to receive as “%s”", "Listo para recibir como «%s»", "可以接收，名称为“%s”", "Готов к приёму как «%s»", "Pronto para receber como “%s”", "Siap menerima sebagai “%s”", "Sẵn sàng nhận với tên “%s”"),
    OTHER_ON("Another plugin is running in the background (%s). Turn it off to receive.", "Hay otro complemento en segundo plano (%s). Apágalo para recibir.", "另一个插件正在后台运行（%s）。请先关闭它再接收。", "В фоне работает другой плагин (%s). Выключите его, чтобы принимать.", "Outro plugin está em segundo plano (%s). Desligue-o para receber.", "Plugin lain berjalan di latar belakang (%s). Matikan dulu untuk menerima.", "Một plugin khác đang chạy nền (%s). Hãy tắt nó để nhận."),
    TO_SEND("To send", "Para enviar", "待发送", "К отправке", "Para enviar", "Untuk dikirim", "Để gửi"),
    HOW("Hold a file or a folder in OpenManager and choose “Send with LocalSend”. You can also send a text.", "Mantén pulsado un archivo o una carpeta en OpenManager y elige «Enviar con LocalSend». También puedes enviar un texto.", "在 OpenManager 中长按文件或文件夹，选择“用 LocalSend 发送”。也可以发送文字。", "Удерживайте файл или папку в OpenManager и выберите «Отправить через LocalSend». Можно отправить и текст.", "Mantenha pressionado um arquivo ou uma pasta no OpenManager e escolha “Enviar com LocalSend”. Também dá para enviar um texto.", "Tekan lama file atau folder di OpenManager lalu pilih “Kirim dengan LocalSend”. Anda juga bisa mengirim teks.", "Nhấn giữ tệp hoặc thư mục trong OpenManager rồi chọn “Gửi bằng LocalSend”. Bạn cũng có thể gửi văn bản."),
    TEXT("Write a text", "Escribir un texto", "输入文字", "Написать текст", "Escrever um texto", "Tulis teks", "Nhập văn bản"),
    FILES("Files: %s · %s", "Archivos: %s · %s", "%s 个文件 · %s", "Файлов: %s · %s", "Arquivos: %s · %s", "%s file · %s", "%s tệp · %s"),
    COUNTING("Counting the files…", "Contando los archivos…", "正在统计文件…", "Подсчёт файлов…", "Contando os arquivos…", "Menghitung file…", "Đang đếm tệp…"),
    NOT_READ("%s could not be read", "%s no se pudieron leer", "%s 个无法读取", "Не удалось прочитать: %s", "%s não puderam ser lidos", "%s tidak dapat dibaca", "%s không đọc được"),
    DEVICES("Devices on your network", "Equipos de tu red", "网络中的设备", "Устройства в вашей сети", "Aparelhos na sua rede", "Perangkat di jaringan Anda", "Thiết bị trong mạng của bạn"),
    LOOKING("Looking… Open LocalSend on the other device, in the same network.", "Buscando… Abre LocalSend en el otro equipo, en la misma red.", "正在搜索… 请在同一网络的另一台设备上打开 LocalSend。", "Поиск… Откройте LocalSend на другом устройстве в той же сети.", "Procurando… Abra o LocalSend no outro aparelho, na mesma rede.", "Mencari… Buka LocalSend di perangkat lain, di jaringan yang sama.", "Đang tìm… Hãy mở LocalSend trên thiết bị kia, trong cùng mạng."),
    SEARCH("Search again", "Buscar otra vez", "重新搜索", "Искать снова", "Procurar de novo", "Cari lagi", "Tìm lại"),
    ADDRESS("By address", "Por dirección", "通过地址", "По адресу", "Por endereço", "Dengan alamat", "Theo địa chỉ"),
    NOBODY("Nobody answers at %s", "Nadie responde en %s", "%s 没有响应", "%s не отвечает", "Ninguém responde em %s", "Tidak ada yang menjawab di %s", "%s không trả lời"),
    CHOOSE_FIRST("First choose what to send", "Primero elige qué enviar", "请先选择要发送的内容", "Сначала выберите, что отправить", "Primeiro escolha o que enviar", "Pilih dulu yang akan dikirim", "Hãy chọn thứ cần gửi trước"),
    TRANSFERS("Transfers", "Transferencias", "传输", "Передачи", "Transferências", "Transfer", "Truyền tệp"),
    CLEAR("Clear", "Limpiar", "清除", "Очистить", "Limpar", "Bersihkan", "Xóa"),
    TO("To %s", "A %s", "发送到 %s", "На %s", "Para %s", "Ke %s", "Đến %s"),
    FROM("From %s", "De %s", "来自 %s", "От %s", "De %s", "Dari %s", "Từ %s"),
    WAITING("waiting for the other person to accept", "esperando a que la otra persona acepte", "等待对方接受", "ожидание подтверждения", "esperando a outra pessoa aceitar", "menunggu orang lain menerima", "đang chờ người kia chấp nhận"),
    SENDING("Sending…", "Enviando…", "正在发送…", "Отправка…", "Enviando…", "Mengirim…", "Đang gửi…"),
    DONE("Done · %s", "Hecho · %s", "完成 · %s", "Готово · %s", "Concluído · %s", "Selesai · %s", "Xong · %s"),
    REFUSED("Not accepted", "No aceptado", "未被接受", "Не принято", "Não aceito", "Tidak diterima", "Không được chấp nhận"),
    CANCELLED("Cancelled · %s", "Cancelado · %s", "已取消 · %s", "Отменено · %s", "Cancelado · %s", "Dibatalkan · %s", "Đã hủy · %s"),
    FAILED("Failed · %s", "Falló · %s", "失败 · %s", "Ошибка · %s", "Falhou · %s", "Gagal · %s", "Lỗi · %s"),
    CANCEL("Cancel", "Cancelar", "取消", "Отмена", "Cancelar", "Batal", "Hủy"),
    OPTIONS("Options", "Opciones", "选项", "Параметры", "Opções", "Opsi", "Tùy chọn"),
    NAME("Name of this device", "Nombre de este equipo", "此设备的名称", "Имя этого устройства", "Nome deste aparelho", "Nama perangkat ini", "Tên thiết bị này"),
    FOLDER("Save in", "Guardar en", "保存到", "Сохранять в", "Salvar em", "Simpan di", "Lưu vào"),
    BAD_FOLDER("It is not a folder that can be written", "No es una carpeta en la que se pueda escribir", "无法写入该文件夹", "В эту папку нельзя записывать", "Não é uma pasta em que se possa gravar", "Bukan folder yang bisa ditulisi", "Không phải thư mục ghi được"),
    PIN("PIN to receive", "PIN para recibir", "接收 PIN", "PIN для приёма", "PIN para receber", "PIN untuk menerima", "PIN để nhận"),
    NO_PIN("None: only your confirmation is needed", "Ninguno: basta con tu confirmación", "无：只需你确认", "Нет: достаточно вашего подтверждения", "Nenhum: basta a sua confirmação", "Tidak ada: cukup konfirmasi Anda", "Không có: chỉ cần bạn xác nhận"),
    ASK_PIN("%s wants a PIN", "%s pide un PIN", "%s 需要 PIN", "%s запрашивает PIN", "%s pede um PIN", "%s meminta PIN", "%s yêu cầu mã PIN"),
    WRONG_PIN("That was not the PIN", "Ese no era el PIN", "PIN 不正确", "Неверный PIN", "Esse não era o PIN", "PIN salah", "Sai mã PIN"),
    WANTS("%s wants to send you files", "%s quiere enviarte archivos", "%s 想向你发送文件", "%s хочет отправить вам файлы", "%s quer enviar arquivos a você", "%s ingin mengirimi Anda file", "%s muốn gửi tệp cho bạn"),
    TO_FOLDER("They will be saved in %s", "Se guardarán en %s", "将保存到 %s", "Будут сохранены в %s", "Serão salvos em %s", "Akan disimpan di %s", "Sẽ được lưu vào %s"),
    MESSAGE_FROM("Message from %s", "Mensaje de %s", "来自 %s 的消息", "Сообщение от %s", "Mensagem de %s", "Pesan dari %s", "Tin nhắn từ %s"),
    ACCEPT("Accept", "Aceptar", "接受", "Принять", "Aceitar", "Terima", "Chấp nhận"),
    REFUSE("Reject", "Rechazar", "拒绝", "Отклонить", "Recusar", "Tolak", "Từ chối"),
    COPY("Copy", "Copiar", "复制", "Копировать", "Copiar", "Salin", "Sao chép"),
    CLOSE("Close", "Cerrar", "关闭", "Закрыть", "Fechar", "Tutup", "Đóng"),
    PLAIN("Without encryption: this device does not use it", "Sin cifrar: ese equipo no lo usa", "未加密：该设备未启用加密", "Без шифрования: устройство его не использует", "Sem criptografia: esse aparelho não a usa", "Tanpa enkripsi: perangkat itu tidak memakainya", "Không mã hóa: thiết bị đó không dùng");

    fun get(vararg args: Any): String {
        val index = when (Locale.getDefault().language) {
            "es" -> 1
            "zh" -> 2
            "ru" -> 3
            "pt" -> 4
            "in", "id" -> 5
            "vi" -> 6
            else -> 0
        }
        // Only the places that are ours: a name can have a % in it.
        var rest = texts[index]
        return buildString {
            for (arg in args) {
                append(rest.substringBefore("%s")).append(arg)
                rest = rest.substringAfter("%s", "")
            }
            append(rest)
        }
    }

    companion object {
        const val LANGUAGES = 7
        fun isComplete(): Boolean = entries.all { it.texts.size == LANGUAGES && it.texts.all { text -> text.isNotBlank() && text.split("%s").size == it.texts[0].split("%s").size } }
    }
}
