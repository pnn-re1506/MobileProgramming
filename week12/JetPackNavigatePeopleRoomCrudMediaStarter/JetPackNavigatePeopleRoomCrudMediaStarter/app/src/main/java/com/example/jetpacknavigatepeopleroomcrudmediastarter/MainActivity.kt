package com.example.jetpacknavigatepeopleroomcrudmediastarter

import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File

private val seedPeople = listOf(
    Person(name = "Ada", age = 36),
    Person(name = "Bob", age = 24),
    Person(name = "Cleo", age = 41),
    Person(name = "Dan", age = 19)
)

@Serializable
object PeopleList

@Serializable
data class PersonDetails(val personId: Int)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = PeopleDatabase.getInstance(applicationContext)
        val dao = db.personDao()

        setContent {
            PeopleNavHost(dao = dao)
        }
    }
}

@Composable
fun PeopleNavHost(dao: PersonDao) {
    val navController: NavHostController = rememberNavController()
    val scope = rememberCoroutineScope()

    // Seed the database with the original four people the first time the
    // app runs on a device, so the list isn't empty on a fresh install —
    // on every later launch, count() > 0 and this is a no-op.
    LaunchedEffect(Unit) {
        if (dao.count() == 0) {
            dao.insertAll(seedPeople)
        }
    }

    val people by dao.getAll().collectAsState(initial = emptyList())

    NavHost(navController = navController, startDestination = PeopleList) {
        composable<PeopleList> {
            PeopleListScreen(
                people = people,
                onPersonClick = { person ->
                    navController.navigate(PersonDetails(personId = person.id))
                },
                onAddPerson = { name, age ->
                    scope.launch { dao.insert(Person(name = name, age = age)) }
                },
                onDeletePerson = { person ->
                    scope.launch { dao.delete(person) }
                }
            )
        }
        composable<PersonDetails> { backStackEntry ->
            val details: PersonDetails = backStackEntry.toRoute()
            val person = people.first { it.id == details.personId }
            PersonDetailsScreen(
                person = person,
                onBackClick = { navController.popBackStack() },
                onUpdatePerson = { updatedName, updatedAge ->
                    scope.launch {
                        dao.update(person.copy(name = updatedName, age = updatedAge))
                    }
                },
                onPhotoTaken = { newPhotoPath ->
                    scope.launch {
                        dao.update(person.copy(photoPath = newPhotoPath))
                    }
                }
            )
        }
    }
}

@Composable
fun PeopleListScreen(
    people: List<Person>,
    onPersonClick: (Person) -> Unit,
    onAddPerson: (name: String, age: Int) -> Unit,
    onDeletePerson: (Person) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AddPersonForm(onAddPerson = onAddPerson)
        HorizontalDivider()
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(items = people, key = { person -> person.id }) { person ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPersonClick(person) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${person.name} (${person.age})",
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onDeletePerson(person) }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete ${person.name}"
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun AddPersonForm(onAddPerson: (name: String, age: Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var ageText by remember { mutableStateOf("") }

    Column(modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it.filter(Char::isDigit) },
                label = { Text("Age") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp)
            )
        }
        Button(
            onClick = {
                val age = ageText.toIntOrNull()
                if (name.isNotBlank() && age != null) {
                    onAddPerson(name.trim(), age)
                    name = ""
                    ageText = ""
                }
            },
            enabled = name.isNotBlank() && ageText.toIntOrNull() != null,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text("Add")
        }
    }
}

@Composable
fun PersonDetailsScreen(
    person: Person,
    onBackClick: () -> Unit,
    onUpdatePerson: (name: String, age: Int) -> Unit,
    onPhotoTaken: (photoPath: String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // key = person.id: without it, this exact bug would be this course's
        // own recomposition-internals lecture all over again — navigating
        // from one person's details to another's reuses the same call site,
        // so a bare remember(pendingPhotoUri) inside PersonPhoto would keep
        // showing the PREVIOUS person's in-flight camera state. NavHost's
        // own per-entry keying (see that lecture's section 1.5) already
        // protects against this for the screen as a whole, the same way it
        // protected EditPersonForm — but it's worth re-anchoring here.
        PersonPhoto(person = person, onPhotoTaken = onPhotoTaken)
        Text(text = "Name: ${person.name}", fontSize = 24.sp)
        Text(
            text = "Age: ${person.age}",
            fontSize = 24.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
        EditPersonForm(person = person, onUpdatePerson = onUpdatePerson)
        Button(onClick = onBackClick, modifier = Modifier.padding(top = 24.dp)) {
            Text("Back")
        }
    }
}

@Composable
fun PersonPhoto(person: Person, onPhotoTaken: (photoPath: String) -> Unit) {
    val context = LocalContext.current

    // The file the camera app is about to write into, and the content://
    // Uri (see PhotoFiles.kt) we hand it so it can do so. Both must be
    // created BEFORE launching the camera, and both must survive this
    // composable being torn down and recreated while the camera app is
    // in the foreground (e.g. on a low-memory device) — remember(person.id)
    // alone would NOT survive that, which is exactly why this is
    // rememberSaveable in spirit but, since a File/Uri isn't directly
    // saveable, is instead recreated fresh on every photo attempt rather
    // than relying on process survival at all.
    var pendingPhotoFile by remember(person.id) { mutableStateOf<File?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingPhotoFile
        if (success && file != null) {
            onPhotoTaken(file.absolutePath)
        }
        pendingPhotoFile = null
    }

    fun launchCamera() {
        val file = newPhotoFile(context, person.id)
        pendingPhotoFile = file
        takePictureLauncher.launch(uriForPhotoFile(context, file))
    }

    val requestCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) launchCamera() }

    val photoPath = person.photoPath
    Box(
        modifier = Modifier
            .size(120.dp)
            .clip(CircleShape)
            .clickable {
                val alreadyGranted = ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED

                // The manifest declaration from Part 1 is necessary but not
                // sufficient — CAMERA is a "dangerous" permission (unlike
                // INTERNET), so the user must also grant it at runtime, the
                // first time (and every time, if they'd previously denied
                // it), via this explicit request.
                if (alreadyGranted) launchCamera() else {
                    requestCameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val bitmap = remember(photoPath) {
            photoPath?.let { BitmapFactory.decodeFile(it) }
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Photo of ${person.name}",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = "No photo of ${person.name} yet — tap to take one",
                modifier = Modifier.fillMaxSize(),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Filled.CameraAlt,
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(28.dp)
                .clip(CircleShape),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun EditPersonForm(person: Person, onUpdatePerson: (name: String, age: Int) -> Unit) {
    var name by remember(person.id) { mutableStateOf(person.name) }
    var ageText by remember(person.id) { mutableStateOf(person.age.toString()) }

    Column(modifier = Modifier
        .fillMaxWidth()
        .padding(top = 24.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it.filter(Char::isDigit) },
                label = { Text("Age") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp)
            )
        }
        Button(
            onClick = {
                val age = ageText.toIntOrNull()
                if (name.isNotBlank() && age != null) {
                    onUpdatePerson(name.trim(), age)
                }
            },
            enabled = name.isNotBlank() && ageText.toIntOrNull() != null,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text("Save")
        }
    }
}
