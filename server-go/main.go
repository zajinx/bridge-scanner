package main

import (
	"encoding/json"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"syscall"
	"time"
	"unsafe"

	"github.com/gorilla/websocket"
)

// ── Windows SendInput API ──────────────────────────────────────────────

var (
	user32     = syscall.NewLazyDLL("user32.dll")
	pSendInput = user32.NewProc("SendInput")
)

const (
	inputKeyboard    = 1
	keyeventfUnicode = 0x0004
	keyeventfKeyup   = 0x0002
	vkReturn         = 0x0D
	vkTab            = 0x09
)

// kbInput mirrors the Windows INPUT struct (keyboard variant, 40 bytes on x64).
type kbInput struct {
	inputType uint32
	_pad0     uint32
	vk        uint16
	scan      uint16
	flags     uint32
	time      uint32
	_pad1     uint32
	extraInfo uintptr
	_pad2     [8]byte
}

func typeText(text, suffix string) {
	var inputs []kbInput
	for _, r := range text {
		inputs = append(inputs,
			kbInput{inputType: inputKeyboard, scan: uint16(r), flags: keyeventfUnicode},
			kbInput{inputType: inputKeyboard, scan: uint16(r), flags: keyeventfUnicode | keyeventfKeyup},
		)
	}
	var vk uint16
	switch suffix {
	case "enter":
		vk = vkReturn
	case "tab":
		vk = vkTab
	}
	if vk != 0 {
		inputs = append(inputs,
			kbInput{inputType: inputKeyboard, vk: vk},
			kbInput{inputType: inputKeyboard, vk: vk, flags: keyeventfKeyup},
		)
	}
	if len(inputs) > 0 {
		pSendInput.Call(
			uintptr(len(inputs)),
			uintptr(unsafe.Pointer(&inputs[0])),
			unsafe.Sizeof(inputs[0]),
		)
	}
}

// ── Config ─────────────────────────────────────────────────────────────

type config struct {
	Port   int    `json:"port"`
	Suffix string `json:"suffix"`
}

func loadConfig() config {
	cfg := config{Port: 7778, Suffix: "enter"}
	data, err := os.ReadFile("config.json")
	if err != nil {
		// Create default config so the user can edit it later
		def, _ := json.MarshalIndent(cfg, "", "  ")
		os.WriteFile("config.json", def, 0644)
		return cfg
	}
	json.Unmarshal(data, &cfg)
	return cfg
}

// ── Scan Log ───────────────────────────────────────────────────────────

func logScan(scanID int64, format, data string) {
	ts := time.Now().Format("2006-01-02 15:04:05")
	line := fmt.Sprintf("[%s] [scan_id=%d] [%s] %s\n", ts, scanID, format, data)

	f, err := os.OpenFile("scan_log.txt", os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0644)
	if err != nil {
		log.Printf("Failed to write scan log: %v", err)
		return
	}
	defer f.Close()
	f.WriteString(line)
}

// ── Photo Upload ───────────────────────────────────────────────────────

var unsafeChars = regexp.MustCompile(`[^a-zA-Z0-9._-]`)

func sanitizeFilename(name string) string {
	name = filepath.Base(name)
	name = unsafeChars.ReplaceAllString(name, "_")
	if name == "" || name == "." || name == ".." {
		name = "upload"
	}
	return name
}

func uploadHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}

	// Limit upload size to 10 MB
	r.Body = http.MaxBytesReader(w, r.Body, 10<<20)

	if err := r.ParseMultipartForm(10 << 20); err != nil {
		http.Error(w, "Failed to parse multipart form: "+err.Error(), http.StatusBadRequest)
		return
	}

	file, header, err := r.FormFile("photo")
	if err != nil {
		http.Error(w, "Missing photo field: "+err.Error(), http.StatusBadRequest)
		return
	}
	defer file.Close()

	barcodeData := r.FormValue("barcode_data")
	format := r.FormValue("format")
	timestamp := r.FormValue("timestamp")
	scanID := r.FormValue("scan_id")

	// Build filename: scan<id>_timestamp_barcodedata.jpg (sanitized)
	baseName := "scan" + scanID + "_" + timestamp + "_" + sanitizeFilename(barcodeData)
	ext := filepath.Ext(header.Filename)
	if ext == "" {
		ext = ".jpg"
	}
	filename := baseName + ext

	// Ensure photos directory exists
	if err := os.MkdirAll("photos", 0755); err != nil {
		http.Error(w, "Cannot create photos dir", http.StatusInternalServerError)
		return
	}

	dst, err := os.Create(filepath.Join("photos", filename))
	if err != nil {
		http.Error(w, "Cannot save file: "+err.Error(), http.StatusInternalServerError)
		return
	}
	defer dst.Close()

	if _, err := io.Copy(dst, file); err != nil {
		http.Error(w, "Failed to save file: "+err.Error(), http.StatusInternalServerError)
		return
	}

	log.Printf("[%s] Photo uploaded: %s (scan_id=%s, format=%s, barcode=%s)",
		now(), filename, scanID, format, barcodeData)

	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(map[string]string{
		"status":   "ok",
		"filename": filename,
	})
}

// ── Scan HTTP endpoint ─────────────────────────────────────────────────

func scanHandler(cfg config) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
			return
		}

		var m struct {
			Data   string `json:"data"`
			Format string `json:"format"`
			ScanID int64  `json:"scan_id"`
		}
		if err := json.NewDecoder(r.Body).Decode(&m); err != nil {
			http.Error(w, "Invalid JSON: "+err.Error(), http.StatusBadRequest)
			return
		}
		if m.Data == "" {
			http.Error(w, "Missing data field", http.StatusBadRequest)
			return
		}
		f := m.Format
		if f == "" {
			f = "UNKNOWN"
		}

		log.Printf("[%s] HTTP Scan [scan_id=%d] [%s]: %s", now(), m.ScanID, f, m.Data)
		logScan(m.ScanID, f, m.Data)
		typeText(m.Data, cfg.Suffix)
		log.Printf("[%s] Typed successfully (HTTP)", now())

		w.Header().Set("Content-Type", "application/json")
		json.NewEncoder(w).Encode(map[string]string{"status": "ok"})
	}
}

// ── WebSocket ──────────────────────────────────────────────────────────

var upgrader = websocket.Upgrader{
	CheckOrigin: func(*http.Request) bool { return true },
}

type msg struct {
	Type   string `json:"type"`
	Data   string `json:"data,omitempty"`
	Format string `json:"format,omitempty"`
	ScanID int64  `json:"scan_id,omitempty"`
}

func now() string { return time.Now().Format("3:04:05 PM") }

func wsHandler(cfg config) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		// If it's not a WebSocket upgrade, ignore (let other handlers match)
		if !strings.Contains(strings.ToLower(r.Header.Get("Upgrade")), "websocket") {
			http.NotFound(w, r)
			return
		}

		c, err := upgrader.Upgrade(w, r, nil)
		if err != nil {
			return
		}
		defer c.Close()
		log.Printf("[%s] Client connected from %s", now(), r.RemoteAddr)

		for {
			_, raw, err := c.ReadMessage()
			if err != nil {
				log.Printf("[%s] Client disconnected", now())
				return
			}

			var m msg
			if json.Unmarshal(raw, &m) != nil {
				c.WriteJSON(map[string]string{"type": "error", "message": "Invalid JSON"})
				continue
			}

			switch m.Type {
			case "ping":
				c.WriteJSON(map[string]string{"type": "pong"})

			case "scan":
				if m.Data == "" {
					c.WriteJSON(map[string]string{"type": "error", "message": "Missing data"})
					continue
				}
				f := m.Format
				if f == "" {
					f = "UNKNOWN"
				}
				log.Printf("[%s] Scan [scan_id=%d] [%s]: %s", now(), m.ScanID, f, m.Data)
				logScan(m.ScanID, f, m.Data)
				typeText(m.Data, cfg.Suffix)
				log.Printf("[%s] Typed successfully", now())
				c.WriteJSON(map[string]string{"type": "ack", "status": "typed"})

			default:
				c.WriteJSON(map[string]string{"type": "error", "message": "Unknown message type"})
			}
		}
	}
}

// ── Main ───────────────────────────────────────────────────────────────

func localIPs() []string {
	var ips []string
	addrs, _ := net.InterfaceAddrs()
	for _, a := range addrs {
		if n, ok := a.(*net.IPNet); ok && !n.IP.IsLoopback() && n.IP.To4() != nil {
			ips = append(ips, n.IP.String())
		}
	}
	return ips
}

func main() {
	cfg := loadConfig()

	mux := http.NewServeMux()
	mux.HandleFunc("/upload", uploadHandler)
	mux.HandleFunc("/scan", scanHandler(cfg))
	mux.HandleFunc("/", wsHandler(cfg))

	log.Println("==================================================")
	log.Println("  Barcode Bridge Server (Go)")
	log.Println("==================================================")
	log.Println()
	log.Println("  Local IP addresses:")
	for _, ip := range localIPs() {
		log.Printf("    %s", ip)
	}
	log.Println()
	log.Printf("  WebSocket listening on port %d  (suffix: %s)", cfg.Port, cfg.Suffix)
	log.Printf("  Photo upload endpoint: POST /upload")
	log.Printf("  Scan sync endpoint:   POST /scan")
	log.Println("  Waiting for scanner to connect...")
	log.Println()

	if err := http.ListenAndServe(fmt.Sprintf(":%d", cfg.Port), mux); err != nil {
		log.Fatalf("[%s] %v", now(), err)
	}
}
