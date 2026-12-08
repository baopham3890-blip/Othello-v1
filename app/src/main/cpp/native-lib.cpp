#include <jni.h>
#include <egaroucid/egaroucid.h>

#include <chrono>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

namespace {
std::mutex g_mutex;
bool g_global_inited = false;
egaroucid_engine* g_engine = nullptr;

template <typename T>
int extract_value(const T& r) {
    if constexpr (requires { r.value; }) {
        return static_cast<int>(r.value);
    } else if constexpr (requires { r.score; }) {
        return static_cast<int>(r.score);
    } else {
        return 0;
    }
}

template <typename T>
int extract_depth(const T& r) {
    if constexpr (requires { r.depth; }) {
        return static_cast<int>(r.depth);
    } else {
        return -1;
    }
}

template <typename T>
int extract_end(const T& r) {
    if constexpr (requires { r.is_end_search; }) {
        return r.is_end_search ? 1 : 0;
    } else {
        return 0;
    }
}

std::vector<int> get_flips_cpp(const int board[64], int idx, int player) {
    std::vector<int> flips;
    if (idx < 0 || idx >= 64 || board[idx] != EGAROUCID_EMPTY) return flips;
    int opp = (player == EGAROUCID_BLACK) ? EGAROUCID_WHITE : EGAROUCID_BLACK;
    int r0 = idx / 8, c0 = idx % 8;
    static const int dr[8] = {-1, -1, -1, 0, 0, 1, 1, 1};
    static const int dc[8] = {-1, 0, 1, -1, 1, -1, 0, 1};
    for (int d = 0; d < 8; ++d) {
        int r = r0 + dr[d], c = c0 + dc[d];
        std::vector<int> line;
        while (r >= 0 && r < 8 && c >= 0 && c < 8) {
            int p = r * 8 + c;
            if (board[p] == opp) {
                line.push_back(p);
            } else if (board[p] == player) {
                if (!line.empty()) {
                    flips.insert(flips.end(), line.begin(), line.end());
                }
                break;
            } else {
                break;
            }
            r += dr[d];
            c += dc[d];
        }
    }
    return flips;
}

bool has_legal_cpp(const int board[64], int player) {
    for (int i = 0; i < 64; ++i) {
        if (board[i] == EGAROUCID_EMPTY && !get_flips_cpp(board, i, player).empty()) {
            return true;
        }
    }
    return false;
}

void move_coord(int m, char out[4]) {
    if (m >= 0 && m < 64) {
        out[0] = static_cast<char>('a' + (m % 8));
        out[1] = static_cast<char>('1' + (m / 8));
        out[2] = '\0';
    } else {
        out[0] = '-';
        out[1] = '-';
        out[2] = '\0';
    }
}
} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_egaroucid_mobile_NativeEngine_nativeInit(JNIEnv* env, jclass, jstring resourceDir) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const char* dir = env->GetStringUTFChars(resourceDir, nullptr);
    if (!dir) {
        return env->NewStringUTF("ERR:null_dir");
    }
    std::string dirStr(dir);
    env->ReleaseStringUTFChars(resourceDir, dir);

    if (!g_global_inited) {
        egaroucid_status st = egaroucid_global_init(dirStr.c_str());
        if (st != EGAROUCID_OK) {
            char buf[96];
            std::snprintf(buf, sizeof(buf), "ERR:global_init_%d", static_cast<int>(st));
            return env->NewStringUTF(buf);
        }
        g_global_inited = true;
    }
    if (!g_engine) {
        g_engine = egaroucid_create();
        if (!g_engine) {
            return env->NewStringUTF("ERR:create_failed");
        }
    }
    return env->NewStringUTF("OK");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_egaroucid_mobile_NativeEngine_nativeSearch(
    JNIEnv* env,
    jclass,
    jintArray board64,
    jint turn,
    jint level,
    jint useBook,
    jint bookAcc,
    jint useMultiThread
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_global_inited || !g_engine) {
        return env->NewStringUTF("{\"ok\":false,\"error\":\"not_initialized\"}");
    }

    jint* raw = env->GetIntArrayElements(board64, nullptr);
    if (!raw) {
        return env->NewStringUTF("{\"ok\":false,\"error\":\"null_board\"}");
    }
    int board[64];
    for (int i = 0; i < 64; ++i) {
        if (raw[i] == 1) board[i] = EGAROUCID_BLACK;
        else if (raw[i] == 2) board[i] = EGAROUCID_WHITE;
        else board[i] = EGAROUCID_EMPTY;
    }
    env->ReleaseIntArrayElements(board64, raw, JNI_ABORT);

    int player = (turn == 1) ? EGAROUCID_BLACK : EGAROUCID_WHITE;

    egaroucid_search_options opt;
    std::memset(&opt, 0, sizeof(opt));
    opt.size = sizeof(opt);
    opt.level = level;
    opt.use_book = useBook;
    opt.book_accuracy_level = bookAcc;
    opt.use_multi_thread = useMultiThread;
    opt.show_log = 0;
    opt.time_limit_ms = -1;

    egaroucid_search_result res;
    std::memset(&res, 0, sizeof(res));
    res.size = sizeof(res);

    auto t0 = std::chrono::steady_clock::now();
    egaroucid_status st = egaroucid_search_array(g_engine, board, player, &opt, &res);
    auto t1 = std::chrono::steady_clock::now();
    long long ms = std::chrono::duration_cast<std::chrono::milliseconds>(t1 - t0).count();

    if (st != EGAROUCID_OK) {
        char buf[128];
        std::snprintf(buf, sizeof(buf), "{\"ok\":false,\"error\":\"search_%d\"}", static_cast<int>(st));
        return env->NewStringUTF(buf);
    }

    char coord[4];
    move_coord(res.move, coord);
    int score = extract_value(res);
    int depth = extract_depth(res);
    int isEnd = extract_end(res);

    char out[256];
    std::snprintf(
        out,
        sizeof(out),
        "{\"ok\":true,\"move\":%d,\"coord\":\"%s\",\"score\":%d,\"depth\":%d,\"end\":%d,\"ms\":%lld}",
        res.move,
        coord,
        score,
        depth,
        isEnd,
        ms
    );
    return env->NewStringUTF(out);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_egaroucid_mobile_NativeEngine_nativeAnalyzeAll(
    JNIEnv* env,
    jclass,
    jintArray board64,
    jint turn,
    jint level,
    jint useBook,
    jint bookAcc,
    jint useMultiThread
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_global_inited || !g_engine) {
        return env->NewStringUTF("{\"ok\":false,\"error\":\"not_initialized\"}");
    }

    jint* raw = env->GetIntArrayElements(board64, nullptr);
    if (!raw) {
        return env->NewStringUTF("{\"ok\":false,\"error\":\"null_board\"}");
    }
    int board[64];
    for (int i = 0; i < 64; ++i) {
        if (raw[i] == 1) board[i] = EGAROUCID_BLACK;
        else if (raw[i] == 2) board[i] = EGAROUCID_WHITE;
        else board[i] = EGAROUCID_EMPTY;
    }
    env->ReleaseIntArrayElements(board64, raw, JNI_ABORT);

    int player = (turn == 1) ? EGAROUCID_BLACK : EGAROUCID_WHITE;
    int opp = (player == EGAROUCID_BLACK) ? EGAROUCID_WHITE : EGAROUCID_BLACK;

    egaroucid_search_options opt;
    std::memset(&opt, 0, sizeof(opt));
    opt.size = sizeof(opt);
    opt.level = level;
    opt.use_book = useBook;
    opt.book_accuracy_level = bookAcc;
    opt.use_multi_thread = useMultiThread;
    opt.show_log = 0;
    opt.time_limit_ms = -1;

    auto t0 = std::chrono::steady_clock::now();

    std::string json = "{\"ok\":true,\"moves\":[";
    bool first = true;
    int bestMove = -1;
    int bestScore = -9999;

    for (int m = 0; m < 64; ++m) {
        if (board[m] != EGAROUCID_EMPTY) continue;
        std::vector<int> flips = get_flips_cpp(board, m, player);
        if (flips.empty()) continue;

        int nextBoard[64];
        std::memcpy(nextBoard, board, sizeof(nextBoard));
        nextBoard[m] = player;
        for (int f : flips) nextBoard[f] = player;

        int score = 0;
        int depth = 0;
        int isEnd = 0;

        if (has_legal_cpp(nextBoard, opp)) {
            egaroucid_search_result res;
            std::memset(&res, 0, sizeof(res));
            res.size = sizeof(res);
            if (egaroucid_search_array(g_engine, nextBoard, opp, &opt, &res) == EGAROUCID_OK) {
                score = -extract_value(res);
                depth = extract_depth(res);
                isEnd = extract_end(res);
            }
        } else if (has_legal_cpp(nextBoard, player)) {
            egaroucid_search_result res;
            std::memset(&res, 0, sizeof(res));
            res.size = sizeof(res);
            if (egaroucid_search_array(g_engine, nextBoard, player, &opt, &res) == EGAROUCID_OK) {
                score = extract_value(res);
                depth = extract_depth(res);
                isEnd = extract_end(res);
            }
        } else {
            int pCnt = 0, oCnt = 0;
            for (int i = 0; i < 64; ++i) {
                if (nextBoard[i] == player) pCnt++;
                else if (nextBoard[i] == opp) oCnt++;
            }
            score = pCnt - oCnt;
            isEnd = 1;
        }

        if (score > bestScore) {
            bestScore = score;
            bestMove = m;
        }

        char coord[4];
        move_coord(m, coord);
        char item[160];
        std::snprintf(
            item,
            sizeof(item),
            "%s{\"move\":%d,\"coord\":\"%s\",\"score\":%d,\"depth\":%d,\"end\":%d}",
            first ? "" : ",",
            m,
            coord,
            score,
            depth,
            isEnd
        );
        json += item;
        first = false;
    }

    auto t1 = std::chrono::steady_clock::now();
    long long ms = std::chrono::duration_cast<std::chrono::milliseconds>(t1 - t0).count();

    char bestCoord[4];
    move_coord(bestMove, bestCoord);
    char tail[160];
    std::snprintf(
        tail,
        sizeof(tail),
        "],\"bestMove\":%d,\"bestCoord\":\"%s\",\"bestScore\":%d,\"ms\":%lld}",
        bestMove,
        bestCoord,
        bestMove >= 0 ? bestScore : 0,
        ms
    );
    json += tail;
    return env->NewStringUTF(json.c_str());
}
