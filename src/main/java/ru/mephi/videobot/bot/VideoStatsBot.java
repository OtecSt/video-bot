package ru.mephi.videobot.bot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.ParseMode;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageReplyMarkup;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import ru.mephi.videobot.domain.Video;
import ru.mephi.videobot.exception.DomainException;
import ru.mephi.videobot.service.VideoService;

import java.util.ArrayList;
import java.util.List;

public class VideoStatsBot extends TelegramLongPollingBot {

    private static final Logger log = LoggerFactory.getLogger(VideoStatsBot.class);

    private final String username;
    private final BotAccessControl access;
    private final VideoService videos;

    public VideoStatsBot(String token, String username, BotAccessControl access, VideoService videos) {
        super(token);
        this.username = username;
        this.access = access;
        this.videos = videos;
    }

    @Override public String getBotUsername() { return username; }

    @Override
    public void onUpdateReceived(Update update) {
        try {
            if (update.hasCallbackQuery()) {
                handleCallback(update.getCallbackQuery());
                return;
            }
            if (update.hasMessage() && update.getMessage().hasText()) {
                handleText(update.getMessage());
            }
        } catch (Throwable t) {
            log.error("Unhandled error in onUpdateReceived", t);
        }
    }

    // ----------------------------------------------------------- text commands

    private void handleText(Message msg) {
        long chatId = msg.getChatId();
        String text = msg.getText().trim();
        String username = msg.getFrom() != null ? msg.getFrom().getUserName() : null;

        if (!access.isAllowed(chatId)) {
            send(chatId, BotMessages.accessDenied());
            log.warn("denied chat_id={} user=@{}", chatId, username);
            return;
        }

        if (text.equals("/start") || text.equals("/help")) {
            send(chatId, BotMessages.help());
            return;
        }
        if (text.startsWith("/add")) {
            String url = text.length() > 4 ? text.substring(4).trim() : "";
            if (url.isEmpty()) { send(chatId, BotMessages.addUsage()); return; }
            handleAdd(chatId, username, url);
            return;
        }
        if (text.equals("/list")) {
            handleList(chatId);
            return;
        }
        // unrecognized — вежливо подсказываем
        send(chatId, BotMessages.help());
    }

    private void handleAdd(long chatId, String username, String url) {
        try {
            VideoService.AddResult result = videos.addByUrl(chatId, username, url);
            sendWithRefreshKeyboard(chatId, BotMessages.added(result.video(), result.wasNew()), result.video().id());
        } catch (DomainException e) {
            send(chatId, BotMessages.addError(e.getMessage()));
        } catch (Exception e) {
            log.error("add failed for chat={} url={}", chatId, url, e);
            send(chatId, "Внутренняя ошибка при добавлении видео.");
        }
    }

    private void handleList(long chatId) {
        try {
            List<Video> all = videos.listAll();
            String body = BotMessages.list(all, videos.totals());
            SendMessage send = baseMessage(chatId, body);
            send.setReplyMarkup(refreshAllKeyboard());
            execute(send);
        } catch (Exception e) {
            log.error("list failed", e);
            send(chatId, "Внутренняя ошибка при получении списка.");
        }
    }

    // -------------------------------------------------------- callback queries

    private void handleCallback(CallbackQuery cq) {
        long chatId = cq.getMessage().getChatId();
        if (!access.isAllowed(chatId)) {
            answerCallback(cq.getId(), "Доступ закрыт");
            return;
        }

        String data = cq.getData();
        try {
            if (data.startsWith("refresh:")) {
                long videoId = Long.parseLong(data.substring("refresh:".length()));
                var refreshed = videos.refreshOne(videoId);
                if (refreshed.isEmpty()) {
                    answerCallback(cq.getId(), "Видео не найдено");
                    return;
                }
                editText(chatId, cq.getMessage().getMessageId(),
                        BotMessages.videoCard(refreshed.get()),
                        refreshKeyboard(videoId));
                answerCallback(cq.getId(), "Обновлено");
                return;
            }
            if (data.equals("refreshAll")) {
                VideoService.RefreshAllResult result = videos.refreshAll();
                List<Video> all = videos.listAll();
                editText(chatId, cq.getMessage().getMessageId(),
                        BotMessages.list(all, videos.totals())
                                + "\n\n" + BotMessages.refreshAllSummary(BotMessages.VideoService_RefreshAllResult.of(result)),
                        refreshAllKeyboard());
                answerCallback(cq.getId(), "Обновлено");
                return;
            }
            answerCallback(cq.getId(), "Неизвестная команда");
        } catch (Exception e) {
            log.error("callback failed: {}", data, e);
            answerCallback(cq.getId(), "Ошибка");
        }
    }

    // ---------------------------------------------------------------- helpers

    private SendMessage baseMessage(long chatId, String text) {
        SendMessage m = new SendMessage(String.valueOf(chatId), text);
        m.setParseMode(ParseMode.HTML);
        m.setDisableWebPagePreview(true);
        return m;
    }

    private void send(long chatId, String text) {
        try { execute(baseMessage(chatId, text)); }
        catch (TelegramApiException e) { log.warn("failed to send: {}", e.getMessage()); }
    }

    private void sendWithRefreshKeyboard(long chatId, String text, long videoId) {
        try {
            SendMessage m = baseMessage(chatId, text);
            m.setReplyMarkup(refreshKeyboard(videoId));
            execute(m);
        } catch (TelegramApiException e) {
            log.warn("failed to send with keyboard: {}", e.getMessage());
        }
    }

    private void editText(long chatId, int messageId, String newText, InlineKeyboardMarkup kb) {
        try {
            EditMessageText edit = new EditMessageText(newText);
            edit.setChatId(String.valueOf(chatId));
            edit.setMessageId(messageId);
            edit.setParseMode(ParseMode.HTML);
            edit.setDisableWebPagePreview(true);
            edit.setReplyMarkup(kb);
            execute(edit);
        } catch (TelegramApiException e) {
            // если текст не изменился — telegram отвечает 400; это нормально
            log.debug("edit message failed: {}", e.getMessage());
        }
    }

    private void answerCallback(String cqId, String text) {
        try {
            AnswerCallbackQuery a = new AnswerCallbackQuery();
            a.setCallbackQueryId(cqId);
            a.setText(text);
            execute(a);
        } catch (TelegramApiException e) {
            log.debug("answer callback failed: {}", e.getMessage());
        }
    }

    private InlineKeyboardMarkup refreshKeyboard(long videoId) {
        InlineKeyboardButton btn = InlineKeyboardButton.builder()
                .text("🔄 Обновить просмотры")
                .callbackData("refresh:" + videoId)
                .build();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(btn));
        return InlineKeyboardMarkup.builder().keyboard(rows).build();
    }

    private InlineKeyboardMarkup refreshAllKeyboard() {
        InlineKeyboardButton btn = InlineKeyboardButton.builder()
                .text("🔄 Обновить все")
                .callbackData("refreshAll")
                .build();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(btn));
        return InlineKeyboardMarkup.builder().keyboard(rows).build();
    }
}
