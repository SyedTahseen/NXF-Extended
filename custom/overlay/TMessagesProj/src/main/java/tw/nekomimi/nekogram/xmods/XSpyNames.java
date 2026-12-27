package tw.nekomimi.nekogram.xmods;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.radolyn.ayugram.AyuConstants;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import tw.nekomimi.nekogram.helpers.PasscodeHelper;

public final class XSpyNames {

    private static volatile byte[] names;

    private XSpyNames() {
    }

    public static void prepare() {
        StringBuilder out = new StringBuilder();
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(
                ApplicationLoader.applicationContext.getDatabasePath(AyuConstants.AYU_DATABASE).getPath(),
                null, SQLiteDatabase.OPEN_READWRITE | SQLiteDatabase.NO_LOCALIZED_COLLATORS)) {
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                UserConfig config = UserConfig.getInstance(account);
                if (!config.isClientActivated() || PasscodeHelper.isAccountHidden(account)) {
                    continue;
                }
                long self = config.getClientUserId();
                out.append("A\t").append(self).append('\t').append(clean(UserObject.getUserName(config.getCurrentUser()))).append('\n');
                HashSet<Long> ids = new HashSet<>();
                for (String table : new String[]{"DeletedMessage", "EditedMessage", "DeletedDialog", "SpyMessageRead", "SpyMessageContentsRead"}) {
                    for (String column : new String[]{"dialogId", "fromId"}) {
                        collect(db, ids, "SELECT DISTINCT " + column + " FROM " + table + " WHERE userId=" + self);
                    }
                }
                collect(db, ids, "SELECT DISTINCT userId FROM SpyLastSeen");
                MessagesStorage storage = MessagesStorage.getInstance(account);
                for (long id : ids) {
                    if (id > 0) {
                        TLRPC.User user = storage.getUserSync(id);
                        if (user != null) {
                            line(out, self, id, user.bot ? "B" : "P", UserObject.getUserName(user));
                        }
                    } else if (id < 0) {
                        TLRPC.Chat chat = storage.getChatSync(-id);
                        if (chat != null) {
                            line(out, self, id, ChatObject.isChannelAndNotMegaGroup(chat) ? "C" : "G", chat.title);
                        }
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        names = out.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static void write(ZipOutputStream zip) throws IOException {
        byte[] data = names;
        names = null;
        if (data != null && data.length > 0) {
            zip.putNextEntry(new ZipEntry("names.tsv"));
            zip.write(data);
            zip.closeEntry();
        }
    }

    private static void collect(SQLiteDatabase db, HashSet<Long> ids, String sql) {
        try (Cursor cursor = db.rawQuery(sql, null)) {
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0));
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void line(StringBuilder out, long self, long id, String type, String name) {
        out.append(self).append('\t').append(id).append('\t').append(type).append('\t').append(clean(name)).append('\n');
    }

    private static String clean(String text) {
        return text == null ? "" : text.replace('\t', ' ').replace('\n', ' ');
    }
}
