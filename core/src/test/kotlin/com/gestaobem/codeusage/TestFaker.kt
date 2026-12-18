package com.gestaobem.codeusage

import io.github.serpro69.kfaker.Faker
import io.github.serpro69.kfaker.fakerConfig

internal fun seededFaker(seed: Long = 20261110L): Faker = Faker(fakerConfig { randomSeed = seed })

internal fun Faker.randomAlpha(
  min: Int = 6,
  max: Int = 12,
): String = string.letterify("?".repeat(random.nextInt(min..max)))
