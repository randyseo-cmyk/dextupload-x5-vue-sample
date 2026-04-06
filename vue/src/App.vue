<template>
  <AppNav :page="page" @navigate="page = $event" />
  <HomeView  v-if="page === 'home'"    @navigate="page = $event" />
  <BoardView v-if="page === 'notice'"  type="notice"  />
  <BoardView v-if="page === 'general'" type="general" />
</template>

<script setup>
import { ref } from 'vue'
import AppNav   from './components/AppNav.vue'
import HomeView from './views/HomeView.vue'
import BoardView from './views/BoardView.vue'

const page = ref('home')
</script>
