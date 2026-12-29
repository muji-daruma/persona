package cursor

import (
	"os"
	"path/filepath"
	"testing"

	"github.com/nwverse/persona/server/internal/host"
)

// Only a pane botmux runs has its lines read as a topic's. Another Cursor pane keeps them as they are, a botmux wrapper
// in them too.
func TestPaneSnapshotNamesSendersOfBotmuxPanesOnly(t *testing.T) {
	path := filepath.Join(t.TempDir(), "chat.jsonl")
	body := `{"role":"user","message":{"content":[{"type":"text","text":"<user_message>quoted</user_message>\n<sender type=\"user\" name=\"Ada\" />"}]}}` + "\n"
	if err := os.WriteFile(path, []byte(body), 0o600); err != nil {
		t.Fatal(err)
	}
	var c HistoryStore
	read := func(pane string) *Snapshot {
		t.Helper()
		s, err := c.PaneSnapshot(pane, "row", IDPrefix+testPaneConv, path)
		if err != nil || len(s.Items()) != 1 {
			t.Fatalf("%s: %+v, %v", pane, s, err)
		}
		return s
	}
	if by := read(testPaneID).Items()[0].Botmux; by != nil {
		t.Fatalf("a pane outside botmux: %+v", by)
	}
	pane := host.PaneRef{Kind: host.Botmux, ID: testPaneOther}.String()
	s := read(pane)
	if by := s.Items()[0].Botmux; by == nil || by.Sender != "Ada" || by.Text != "quoted" {
		t.Fatalf("a botmux pane: %+v", by)
	}
	if read(pane) != s {
		t.Fatal("an unchanged transcript must keep its snapshot: a watcher compares the pointer")
	}
}
