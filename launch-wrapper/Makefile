CC ?= gcc
CFLAGS ?= -O2 -Wall -Wextra -Werror
TARGET := launch-wrapper

.PHONY: all dynamic static-musl clean

all: $(TARGET)

$(TARGET): launch-wrapper.c
	$(CC) $(CFLAGS) -static -s -o $@ $<

dynamic: launch-wrapper.c
	$(CC) $(CFLAGS) -o $(TARGET) $<

static-musl: launch-wrapper.c Containerfile
	podman build --output type=local,dest="$(CURDIR)" -f Containerfile "$(CURDIR)"

clean:
	rm -f $(TARGET)
