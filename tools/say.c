/* say <data dir> <voice> <rate> <pitch> <out.raw>  -- text on stdin; writes 16-bit mono samples and prints the rate */
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include "RHVoice.h"
static FILE *out; static int rate = 24000;
static int sr(int r, void *u) { rate = r; return 1; }
static int play(const short *s, unsigned n, void *u) { fwrite(s, 2, n, out); return 1; }
int main(int c, char **v) {
  static char text[4096]; size_t n = fread(text, 1, sizeof text - 1, stdin);
  RHVoice_init_params p; memset(&p, 0, sizeof p); p.data_path = v[1]; p.config_path = "/tmp/none"; p.callbacks.set_sample_rate = sr; p.callbacks.play_speech = play;
  RHVoice_tts_engine e = RHVoice_new_tts_engine(&p); if (!e) { fprintf(stderr, "no engine\n"); return 1; }
  RHVoice_synth_params s; memset(&s, 0, sizeof s); s.voice_profile = v[2]; s.absolute_rate = atof(v[3]); s.absolute_pitch = atof(v[4]); s.absolute_volume = 0; s.relative_rate = s.relative_pitch = s.relative_volume = 1; s.punctuation_mode = RHVoice_punctuation_none; s.capitals_mode = RHVoice_capitals_off;
  out = fopen(v[5], "wb"); RHVoice_message m = RHVoice_new_message(e, text, n, RHVoice_message_text, &s, NULL); if (!m) { fprintf(stderr, "no message\n"); return 2; }
  int ok = RHVoice_speak(m); RHVoice_delete_message(m); fclose(out); printf("%d\n", rate); fflush(stdout); _Exit(ok ? 0 : 3);
}
