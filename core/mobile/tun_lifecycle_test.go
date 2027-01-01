package clashmicore

import (
	"errors"
	"os"
	"os/exec"
	"strings"
	"syscall"
	"testing"

	"github.com/metacubex/mihomo/listener"
	LC "github.com/metacubex/mihomo/listener/config"
	"github.com/metacubex/mihomo/tunnel"
)

func TestTunLifecycle(t *testing.T) {
	// Start changes process-wide Mihomo state, including the home directory.
	scenario := os.Getenv("CLASHMI_TUN_CASE")
	if scenario == "" {
		for _, name := range []string{"reuse", "parse", "apply"} {
			t.Run(name, func(t *testing.T) {
				cmd := exec.Command(os.Args[0], "-test.run=^TestTunLifecycle$")
				cmd.Env = append(os.Environ(), "CLASHMI_TUN_CASE="+name)
				if out, err := cmd.CombinedOutput(); err != nil {
					t.Fatalf("%v: %s", err, out)
				}
			})
		}
		return
	}
	fd, err := syscall.Open(os.DevNull, syscall.O_RDWR, 0)
	if err != nil {
		t.Fatal(err)
	}
	if scenario == "reuse" {
		cfg := LC.Tun{Enable: true, FileDescriptor: fd, IncludeUIDRange: []string{"invalid"}}
		listener.LastTunConf = cfg
		running = true
		Stop()
		if listener.GetTunConf().Enable {
			t.Error("stop retained enabled TUN")
		}
		listener.ReCreateTun(cfg, tunnel.Tunnel)
		if listener.GetTunConf().Enable {
			t.Error("same fd skipped listener creation with invalid range")
		}
		return
	}
	input, want := "rules: [NOT-A-RULE]\n", "parse/apply mihomo config"
	if scenario == "apply" {
		input, want = "tun:\n  include-uid-range: [invalid]\n", "TUN listener did not start"
	}
	path := writeTempFile(t, "config.yaml", input)
	err = Start(path, "", "", t.TempDir(), fd, "", "")
	if err == nil || !strings.Contains(err.Error(), want) {
		t.Fatalf("expected %q, got %v", want, err)
	}
	var stat syscall.Stat_t
	if err = syscall.Fstat(fd, &stat); !errors.Is(err, syscall.EBADF) && stat.Mode&syscall.S_IFMT == syscall.S_IFCHR {
		t.Error("failed start leaked the supplied device fd")
	}
}
