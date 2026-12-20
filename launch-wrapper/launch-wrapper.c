#define _POSIX_C_SOURCE 200809L

#include <errno.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <unistd.h>

static volatile sig_atomic_t g_child_pid = 0;

static const int FORWARDED_SIGNALS[] = {
  SIGTERM,
  SIGINT,
  SIGHUP,
  SIGQUIT,
  SIGUSR1,
  SIGUSR2,
  SIGWINCH,
};

static const int IGNORED_SIGNALS[] = {
  SIGTSTP,
  SIGTTIN,
  SIGTTOU,
};

static void forward_signal(int sig) {
  int saved_errno = errno;
  pid_t pid = (pid_t)g_child_pid;
  if (pid > 0) {
    kill(-pid, sig);
  }
  errno = saved_errno;
}

static void reset_signals(void) {
  struct sigaction sa;
  sa.sa_handler = SIG_DFL;
  sigemptyset(&sa.sa_mask);
  sa.sa_flags = 0;

  for (size_t i = 0; i < sizeof(FORWARDED_SIGNALS) / sizeof(FORWARDED_SIGNALS[0]); i++) {
    sigaction(FORWARDED_SIGNALS[i], &sa, NULL);
  }
  for (size_t i = 0; i < sizeof(IGNORED_SIGNALS) / sizeof(IGNORED_SIGNALS[0]); i++) {
    sigaction(IGNORED_SIGNALS[i], &sa, NULL);
  }
}

int main(int argc, char *argv[]) {
  int cmd_idx = 1;
  if (cmd_idx < argc && strcmp(argv[cmd_idx], "--") == 0) {
    cmd_idx++;
  }
  if (cmd_idx >= argc) {
    fprintf(stderr, "Usage: %s [--] <command> [args...]\n", argv[0]);
    return 1;
  }

  /* Ignore job-control stop signals in PID 1. */
  struct sigaction ign;
  ign.sa_handler = SIG_IGN;
  sigemptyset(&ign.sa_mask);
  ign.sa_flags = 0;
  for (size_t i = 0; i < sizeof(IGNORED_SIGNALS) / sizeof(IGNORED_SIGNALS[0]); i++) {
    sigaction(IGNORED_SIGNALS[i], &ign, NULL);
  }

  /* Block forwarded signals across fork() to avoid racing on g_child_pid. */
  sigset_t fwd_mask;
  sigset_t old_mask;
  sigemptyset(&fwd_mask);
  for (size_t i = 0; i < sizeof(FORWARDED_SIGNALS) / sizeof(FORWARDED_SIGNALS[0]); i++) {
    sigaddset(&fwd_mask, FORWARDED_SIGNALS[i]);
  }
  if (sigprocmask(SIG_BLOCK, &fwd_mask, &old_mask) < 0) {
    perror("sigprocmask");
    return 1;
  }

  struct sigaction fwd;
  fwd.sa_handler = forward_signal;
  sigemptyset(&fwd.sa_mask);
  fwd.sa_flags = 0;
  for (size_t i = 0; i < sizeof(FORWARDED_SIGNALS) / sizeof(FORWARDED_SIGNALS[0]); i++) {
    sigaction(FORWARDED_SIGNALS[i], &fwd, NULL);
  }

  pid_t child_pid = fork();
  if (child_pid < 0) {
    perror("fork");
    return 1;
  }

  if (child_pid == 0) {
    /* Put child in its own process group and hand it foreground TTY control. */
    if (setpgid(0, 0) < 0) {
      perror("setpgid");
      _exit(1);
    }
    if (isatty(STDIN_FILENO)) {
      /* SIGTTOU is still SIG_IGN here, so tcsetpgrp will not stop us. */
      (void)tcsetpgrp(STDIN_FILENO, getpid());
    }

    reset_signals();
    sigprocmask(SIG_SETMASK, &old_mask, NULL);

    execvp(argv[cmd_idx], &argv[cmd_idx]);
    int err = errno;
    perror(argv[cmd_idx]);
    _exit(err == ENOENT ? 127 : 126);
  }

  /* Parent (PID 1): ensure process group is set, publish PID, unblock signals. */
  (void)setpgid(child_pid, child_pid);
  g_child_pid = child_pid;
  sigprocmask(SIG_SETMASK, &old_mask, NULL);

  int exit_code = 0;
  for (;;) {
    int status = 0;
    pid_t pid = waitpid(-1, &status, WUNTRACED);
    if (pid < 0) {
      if (errno == EINTR) {
        continue;
      }
      if (errno == ECHILD) {
        break;
      }
      perror("waitpid");
      exit_code = 1;
      break;
    }

    if (pid == child_pid) {
      if (WIFSTOPPED(status)) {
        /* Resume immediately so Ctrl+Z never leaves the container frozen. */
        kill(-child_pid, SIGCONT);
        kill(-child_pid, SIGWINCH);
        continue;
      }
      if (WIFEXITED(status)) {
        exit_code = WEXITSTATUS(status);
        break;
      }
      if (WIFSIGNALED(status)) {
        exit_code = 128 + WTERMSIG(status);
        break;
      }
    }
    /* Any other pid is a reaped orphaned grandchild; keep waiting. */
  }

  return exit_code;
}
