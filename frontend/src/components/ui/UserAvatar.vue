<template>
  <span
    class="relative inline-flex shrink-0 select-none items-center justify-center rounded-full"
    :style="boxStyle"
  >
    <img
      v-if="avatarSrc && !failed"
      :src="avatarSrc"
      :alt="altText"
      class="size-full rounded-full object-cover ring-1 ring-line-3"
      @error="failed = true"
    />
    <span
      v-else
      class="flex size-full items-center justify-center rounded-full bg-accent/15 font-bold text-accent uppercase ring-1 ring-accent/25"
      :style="fontStyle"
      aria-hidden="true"
    >
      {{ initial }}
    </span>
    <span
      v-if="badge > 0"
      class="tabular absolute -top-1 -right-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-accent px-1 text-[10px] leading-none font-bold text-on-accent ring-2 ring-side"
    >
      {{ badge > 9 ? '9+' : badge }}
    </span>
  </span>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import API from '/src/model/api'
import { userDisplayLabel, userInitial } from '/src/lib/invites'

const props = defineProps({
  user: { type: Object, default: null },
  size: { type: Number, default: 32 },
  badge: { type: Number, default: 0 },
  alt: { type: String, default: '' },
})

const failed = ref(false)
const avatarSrc = computed(() => API.userAvatarURL(props.user))
const initial = computed(() => userInitial(props.user))
const altText = computed(() => props.alt || userDisplayLabel(props.user))

watch(avatarSrc, () => {
  failed.value = false
})

const boxStyle = computed(() => ({
  width: `${props.size}px`,
  height: `${props.size}px`,
}))

const fontStyle = computed(() => ({
  fontSize: `${Math.max(11, Math.round(props.size * 0.42))}px`,
}))
</script>
