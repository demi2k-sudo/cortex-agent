package cortex.agent.adapter.telegram;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import cortex.agent.domain.IncomingMessage;

import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class TelegramJson {
    private static final JsonFactory FACTORY = new JsonFactory();

    public static List<IncomingMessage> parseUpdates(InputStream is) {
        List<IncomingMessage> messages = new ArrayList<>();
        try (JsonParser parser = FACTORY.createParser(is)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) return messages;
            
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String fieldName = parser.getCurrentName();
                if ("result".equals(fieldName)) {
                    parser.nextToken(); // START_ARRAY
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        IncomingMessage msg = parseUpdate(parser);
                        if (msg != null) {
                            messages.add(msg);
                        }
                    }
                } else if (parser.currentToken() == JsonToken.START_OBJECT || parser.currentToken() == JsonToken.START_ARRAY) {
                    parser.skipChildren();
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse Telegram updates", e);
        }
        return messages;
    }

    private static IncomingMessage parseUpdate(JsonParser parser) throws Exception {
        long updateId = 0;
        long messageId = 0;
        long chatId = 0;
        long userId = 0;
        String text = null;
        Instant date = null;

        while (parser.nextToken() != JsonToken.END_OBJECT) {
            String field = parser.getCurrentName();
            if ("update_id".equals(field)) {
                parser.nextToken();
                updateId = parser.getLongValue();
            } else if ("message".equals(field)) {
                parser.nextToken(); // START_OBJECT
                while (parser.nextToken() != JsonToken.END_OBJECT) {
                    String msgField = parser.getCurrentName();
                    if ("message_id".equals(msgField)) {
                        parser.nextToken();
                        messageId = parser.getLongValue();
                    } else if ("date".equals(msgField)) {
                        parser.nextToken();
                        date = Instant.ofEpochSecond(parser.getLongValue());
                    } else if ("text".equals(msgField)) {
                        parser.nextToken();
                        text = parser.getText();
                    } else if ("chat".equals(msgField)) {
                        parser.nextToken(); // START_OBJECT
                        while (parser.nextToken() != JsonToken.END_OBJECT) {
                            if ("id".equals(parser.getCurrentName())) {
                                parser.nextToken();
                                chatId = parser.getLongValue();
                            } else if (parser.currentToken() == JsonToken.START_OBJECT || parser.currentToken() == JsonToken.START_ARRAY) {
                                parser.skipChildren();
                            }
                        }
                    } else if ("from".equals(msgField)) {
                        parser.nextToken(); // START_OBJECT
                        while (parser.nextToken() != JsonToken.END_OBJECT) {
                            if ("id".equals(parser.getCurrentName())) {
                                parser.nextToken();
                                userId = parser.getLongValue();
                            } else if (parser.currentToken() == JsonToken.START_OBJECT || parser.currentToken() == JsonToken.START_ARRAY) {
                                parser.skipChildren();
                            }
                        }
                    } else if (parser.currentToken() == JsonToken.START_OBJECT || parser.currentToken() == JsonToken.START_ARRAY) {
                        parser.skipChildren();
                    }
                }
            } else if (parser.currentToken() == JsonToken.START_OBJECT || parser.currentToken() == JsonToken.START_ARRAY) {
                parser.skipChildren();
            }
        }
        
        if (text != null) {
            return new IncomingMessage(chatId, userId, text, messageId, updateId, date != null ? date : Instant.now());
        }
        return null;
    }
}
