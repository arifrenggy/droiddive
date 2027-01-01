# Notifikasi push MCP untuk Direct Chat

## Temuan transport saat ini
- MCP DroidDive adalah Streamable HTTP stateless: hanya POST /mcp, respons JSON tunggal,
  tanpa SSE, tanpa Mcp-Session-Id, server tidak pernah mengirim notifikasi.
- MiniHttpServer menulis respons terbuffer penuh (Content-Length); belum ada streaming.
- Semua request sudah melewati RemoteAccess (token) sebelum mencapai endpoint MCP.
- Direct Chat baru masuk lewat DirectChatStore.enqueue, yang sudah memicu webhook.

## Desain (aditif, klien lama tetap jalan)
1. HttpResponse mendapat produser stream opsional; MiniHttpServer menulisnya sebagai
   chunked transfer encoding lalu menutup koneksi. Respons biasa tidak berubah.
2. McpPushHub (core/mcp): registry subscriber stream yang terautentikasi.
   publish() menyiarkan satu notifikasi JSON-RPC ke semua subscriber.
3. GET /mcp dengan Accept: text/event-stream membuka stream notifikasi SSE
   (standar Streamable HTTP untuk pesan server->klien). initialize POST kini
   mengembalikan header Mcp-Session-Id; GET boleh membawanya dan di-echo.
   Stream hanya dibuka bila Direct Control aktif; heartbeat komentar tiap 15 detik.
4. Notifikasi: method notifications/droiddive/direct_chat,
   params {id, kind, conversation_id?, created_at}. Tanpa isi teks:
   agen mengambil isi lewat direct_inbox lalu menjawab direct_reply.
5. Presence: subscriber push terhitung agent_online bersama webhook/direct_wait.
   direct_status melaporkan push_subscribers.
6. Instruksi MCP + deskripsi tool: tiga cara bangun berurutan rekomendasi
   (1 push notifikasi koneksi persisten, 2 webhook, 3 loop direct_wait).
7. README jujur: push hanya sampai ke koneksi yang terbuka.

## Verifikasi
- Unit test McpRpc: GET tanpa Accept SSE ditolak; stream menerima notifikasi
  setelah publish; initialize memberi Mcp-Session-Id.
- Build hijau GitHub Actions arm64 + ukuran APK.
- Runtime HP + agen persisten: uji manual Arif (belum terverifikasi CI).

## Batas
- Agen offline / koneksi tertutup tidak menerima push; webhook/loop/relay tetap perlu.
- Jalur relay/gateway yang hanya meneruskan request-response mungkin tidak
  meneruskan stream GET; jalur langsung (LAN/USB/Tailscale Funnel ke server lokal)
  adalah jalur yang dirancang untuk stream ini.
