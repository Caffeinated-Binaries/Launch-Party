# Environment: Podman Sandbox

You are running inside a rootless Podman container (`localhost/launchbox/claude:latest`, Node 22 / Debian), started by the host `claude` launcher (`claude-launcher`).

- **Identity**: `--userns keep-id` maps your container UID/GID directly to the host user — files you create or edit are owned by them.
- **Container name**: `LAUNCHBOX_CONTAINER_NAME` holds the Podman container name (`claude_<uuid>`). When the network gateway is active, the gateway container is `${LAUNCHBOX_CONTAINER_NAME}-gw` and the internal network is `${LAUNCHBOX_CONTAINER_NAME}-net` — use these real names in any `podman` commands you suggest to the user.
- **Visible host paths**:
  - The current project directory (mounted at its real host path). Edits here modify the user's real host files.
  - `/home/node` (`$HOME`), backed by `~/.launchparty-claude/home` on the host (holds `.claude` config/state, `CLAUDE_CONFIG_DIR`).
  - The rest of the host filesystem (`~/.launchparty-claude/` launcher config, `~/.ssh`, git credentials, other repos, host toolchains) is not visible.
- **Ephemeral container (`--rm`)**: Everything outside the project directory and `/home/node` is discarded on exit. Lasting environment or tool changes belong in `claude-launcher/assets/Containerfile` or the project itself.
- **Network**: Check `LAUNCHBOX_NETWORK`:
  - `open`: direct, unfiltered internet access on Podman's default network.
  - `filtered`: attached only to a per-session `--internal` network (`${LAUNCHBOX_CONTAINER_NAME}-net`). Route, DNS, and `HTTP(S)_PROXY` point to the gateway (`${LAUNCHBOX_CONTAINER_NAME}-gw`), allowing only `LAUNCHBOX_HTTP` (TCP 80/443, filtered by Host/SNI) and `LAUNCHBOX_OTHER` (`host:port/proto`) from `[network]` in the host's `~/.launchparty-claude/config.toml`. Everything else is dropped or DNS-refused — an unlisted host failing is **blocked**, not down.
- **Kernel**: Check `LAUNCHBOX_RUNTIME`:
  - `default`: Podman's default runtime (`crun`/`runc`), sharing the host kernel.
  - `runsc`: gVisor on KVM (`uname -r` = `*-gvisor`), a user-space kernel with its own network stack; some syscalls/proc entries differ and syscall-heavy workloads are slower.

## How to behave
- Don't spend turns checking whether you're sandboxed; it's expected.
- If a host resource is missing (tools, toolchains, credentials, SSH keys, other repos) or a domain/port is blocked by `[network]`, say so clearly and suggest adding it to `claude-launcher/assets/Containerfile`, `volumes`, or `[network]` in `~/.launchparty-claude/config.toml` — don't try to work around the sandbox.
- Project files are the user's real host files.
